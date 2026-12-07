/****************************************************************************************************

BASIC! is an implementation of the Basic programming language for
Android devices.

Copyright (C) 2010 - 2015 Paul Laughton

This file is part of BASIC! for Android

    BASIC! is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    BASIC! is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with BASIC!.  If not, see <http://gnu.org>.

    You may contact the author or current maintainers at http://freeforums.org

*************************************************************************************************/

package com.rfo.hbasic;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemClickListener;
import android.widget.AdapterView.OnItemLongClickListener;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import static com.rfo.hbasic.Editor.GO_UP;
import static com.rfo.hbasic.Editor.addDirMark;
import static com.rfo.hbasic.Editor.getDisplayPath;
import static com.rfo.hbasic.Editor.goUp;
import static com.rfo.hbasic.Editor.isMarkedDir;
import static com.rfo.hbasic.Editor.stripDirMark;

/**
 * Refs #8 (https://github.com):
 * Basic file browser supporting navigation, multi-select (long-press),
 * Copy, Cut, Paste, single-item Rename, and Delete with confirmation.
 */
public class FileManager extends Activity {
	private static final String LOGTAG = "FilesBrowser";

	private enum ClipboardMode {
		NONE, COPY, CUT
	}

	private Basic.ColoredTextAdapter mAdapter;
	private Toast mToast = null;

	private String mRootPath; // top rfo-basic root
	private String mDirPath; // absolute current path
	private Basic.mOutputArray<String> FL = new Basic.mOutputArray<String>();
	private ArrayList<String> mRawNames = new ArrayList<String>();	// actual file/dir names aligned with FL

	private final Set<String> mSelectedNames = new HashSet<String>();
	private final ArrayList<File> mClipboardFiles = new ArrayList<File>();
	private ClipboardMode mClipboardMode = ClipboardMode.NONE;

	private TextView mTvTitle;
	private TextView mTvPath;
	private LinearLayout mActionBar;
	private Button mBtnBack;
	private Button mBtnCopy;
	private Button mBtnCut;
	private Button mBtnRename;
	private Button mBtnDelete;

	@Override
	public void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		requestWindowFeature(Window.FEATURE_NO_TITLE); // Use our custom header bar with Back button
		setRequestedOrientation(Settings.getScreenOrientation(this));
		Basic.installOnBackPressed(this);

		Basic.InitDirs();
		mRootPath = canonicalOrAbs(Basic.getFilePath());
		mDirPath = mRootPath;

		setContentView(R.layout.file_manager);

		mTvTitle = (TextView) findViewById(R.id.tvFilesTitle);
		mTvPath = (TextView) findViewById(R.id.tvFilesPath);
		mActionBar = (LinearLayout) findViewById(R.id.filesActionBar);
		mBtnBack = (Button) findViewById(R.id.btnFilesBack);
		mBtnCopy = (Button) findViewById(R.id.btnFileCopy);
		mBtnCut = (Button) findViewById(R.id.btnFileCut);
		mBtnRename = (Button) findViewById(R.id.btnFileRename);
		mBtnDelete = (Button) findViewById(R.id.btnFileDelete);

		mAdapter = new Basic.ColoredTextAdapter(this, FL, Basic.defaultTextStyle);

		ListView lv = (ListView) findViewById(R.id.deleteFile);
		lv.setAdapter(mAdapter);
		lv.setTextFilterEnabled(false);
		lv.setBackgroundColor(mAdapter.getBackgroundColor());
		lv.setDivider(new ColorDrawable(mAdapter.getLineColor()));
		lv.setDividerHeight(1);

		// Top-left Back button: cancel any pending action and return immediately to
		// Editor
		mBtnBack.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				clearStateAndExit();
			}
		});

		// Long-press: select item and open contextual action bar
		lv.setOnItemLongClickListener(new OnItemLongClickListener() {
			@Override
			public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
				if (position < 0 || position >= mRawNames.size())
					return true;
				String name = mRawNames.get(position);
				if (GO_UP.equals(name))
					return true;

				// If a Copy/Cut was pending, cancel it and start fresh selection
				if (mClipboardMode != ClipboardMode.NONE) {
					mClipboardMode = ClipboardMode.NONE;
					mClipboardFiles.clear();
				}

				toggleSelection(name, position);
				return true;
			}
		});

		// Short tap: toggle selection if already selecting, otherwise navigate
		// directories
		lv.setOnItemClickListener(new OnItemClickListener() {
			@Override
			public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
				if (position < 0 || position >= mRawNames.size())
					return;
				String name = mRawNames.get(position);

				if (GO_UP.equals(name)) {
					if (isAtRoot()) {
						Toast_Now("Already at " + getDisplayPath(mRootPath));
						return;
					}
					String upPath = canonicalOrAbs(goUp(mDirPath));
					if (upPath.equals(mDirPath) || !upPath.startsWith(mRootPath)) {
						Toast_Now("Directory Error: Cannot Go Up");
					} else {
						mSelectedNames.clear();
						mDirPath = upPath;
						updateList();
					}
					return;
				}

				// If currently in multi-select mode, single tap toggles selection
				if (!mSelectedNames.isEmpty()) {
					toggleSelection(name, position);
					return;
				}

				File target = new File(mDirPath, name);
				if (target.isDirectory()) {
					mDirPath = canonicalOrAbs(target.getPath());
					updateList();
				} else {
					Toast_Now("Long-press to select files");
				}
			}
		});

		setupActionBarListeners();
		updateList();
	}

	private void setupActionBarListeners() {
		// Copy OR Paste
		mBtnCopy.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				if (mClipboardMode == ClipboardMode.NONE) {
					startClipboardOperation(ClipboardMode.COPY);
				} else {
					performPaste();
				}
			}
		});

		// Cut OR Cancel copy / Cancel cut
		mBtnCut.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				if (mClipboardMode == ClipboardMode.NONE) {
					startClipboardOperation(ClipboardMode.CUT);
				} else {
					mClipboardMode = ClipboardMode.NONE;
					mClipboardFiles.clear();
					updateActionBar();
					Toast_Now("Cancelled");
				}
			}
		});

		// Rename (enabled only when 1 item is selected)
		mBtnRename.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				if (mSelectedNames.size() != 1)
					return;
				String oldName = mSelectedNames.iterator().next();
				promptRename(oldName);
			}
		});

		// Delete (shows confirmation dialog)
		mBtnDelete.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				if (mSelectedNames.isEmpty())
					return;
				confirmDelete();
			}
		});
	}

	private void toggleSelection(String name, int position) {
		if (mSelectedNames.contains(name)) {
			mSelectedNames.remove(name);
			FL.styLists.get(position).selected = false;
		} else {
			mSelectedNames.add(name);
			FL.styLists.get(position).selected = true;
		}
		mAdapter.notifyDataSetChanged();
		updateActionBar();
	}

	private void startClipboardOperation(ClipboardMode mode) {
		if (mSelectedNames.isEmpty())
			return;
		mClipboardFiles.clear();
		for (String name : mSelectedNames) {
			mClipboardFiles.add(new File(mDirPath, name));
		}
		mClipboardMode = mode;
		mSelectedNames.clear();
		clearListSelectionHighlights();
		updateActionBar();
		Toast_Now((mode == ClipboardMode.COPY ? "Copy: " : "Cut: ")
				+ mClipboardFiles.size() + " item(s) — navigate & tap Paste");
	}

	private void updateActionBar() {
		if (mClipboardMode != ClipboardMode.NONE) {
			mActionBar.setVisibility(View.VISIBLE);
			mBtnCopy.setText("Paste");
			mBtnCopy.setEnabled(true);
			mBtnCopy.setAlpha(1.0f);

			mBtnCut.setText(mClipboardMode == ClipboardMode.COPY ? "Cancel copy" : "Cancel cut");
			mBtnCut.setEnabled(true);
			mBtnCut.setAlpha(1.0f);

			mBtnRename.setVisibility(View.GONE);
			mBtnDelete.setVisibility(View.GONE);
			mTvTitle.setText(getString(R.string.fileman_name) + " (" + (mClipboardMode == ClipboardMode.COPY ? "Copy " : "Cut ")
					+ mClipboardFiles.size() + ")");
			return;
		}

		int count = mSelectedNames.size();
		if (count == 0) {
			mActionBar.setVisibility(View.GONE);
			mTvTitle.setText(getResources().getString(R.string.fileman_name));
			return;
		}

		mActionBar.setVisibility(View.VISIBLE);
		mBtnCopy.setText("Copy");
		mBtnCopy.setEnabled(true);
		mBtnCopy.setAlpha(1.0f);

		mBtnCut.setText("Cut");
		mBtnCut.setEnabled(true);
		mBtnCut.setAlpha(1.0f);

		mBtnRename.setVisibility(View.VISIBLE);
		boolean single = (count == 1);
		mBtnRename.setEnabled(single);
		mBtnRename.setAlpha(single ? 1.0f : 0.4f);
		mBtnRename.setTextColor(single ? Color.WHITE : Color.GRAY);
		mBtnDelete.setVisibility(View.VISIBLE);
		mBtnDelete.setEnabled(true);
		mBtnDelete.setAlpha(1.0f);
		mTvTitle.setText(getString(R.string.fileman_name) + " (" + count + " selected)");
	}

	private void promptRename(final String oldName) {
		final AlertDialog.Builder alert = new AlertDialog.Builder(this);
		final EditText input = new EditText(this);
		input.setText(oldName);
		input.setInputType(InputType.TYPE_CLASS_TEXT);
		input.selectAll();
		alert.setTitle("Rename");
		alert.setView(input);
		alert.setCancelable(true);
		alert.setPositiveButton("OK", new DialogInterface.OnClickListener() {
			@Override
			public void onClick(DialogInterface dialog, int which) {
				String newName = input.getText().toString().trim();
				if (newName.isEmpty() || newName.contains("/") || newName.equals(".") || newName.equals("..")) {
					Toast_Now("Invalid name");
					return;
				}
				if (newName.equals(oldName))
					return;
				File src = new File(mDirPath, oldName);
				File dst = new File(mDirPath, newName);
				if (dst.exists()) {
					Toast_Now("Destination already exists");
					return;
				}
				if (src.renameTo(dst)) {
					mSelectedNames.clear();
					updateList();
					Toast_Now("Renamed to " + newName);
				} else {
					Toast_Now("Rename failed");
				}
			}
		});
		alert.setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
			@Override
			public void onClick(DialogInterface dialog, int which) {
				dialog.cancel();
			}
		});
		alert.show();
	}

	private void confirmDelete() {
		final ArrayList<String> targets = new ArrayList<String>(mSelectedNames);
		Collections.sort(targets);

		String msg = (targets.size() == 1)
			? "Delete " + Editor.quote(targets.get(0)) + "?"
			: "Delete " + targets.size() + " selected items?";

		AlertDialog.Builder alertBuild = new AlertDialog.Builder(this);
		alertBuild
			.setTitle("Confirm Delete")
			.setMessage(msg)
			.setCancelable(true)
			.setPositiveButton("DELETE", new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface dialog, int id) {
					dialog.cancel();
					int deleted = 0;
					for (String name : targets) {
						File f = new File(mDirPath, name);
						if (deleteRecursive(f)) deleted++;
					}
					mSelectedNames.clear();
					updateList();
					Toast_Now("Deleted " + deleted + " item(s)");
				}
			})
			.setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface dialog, int id) {
					dialog.cancel();
				}
			});

		alertBuild.show();
	}

	private void performPaste() {
		if (mClipboardFiles.isEmpty() || mClipboardMode == ClipboardMode.NONE)
			return;
		final File destDir = new File(mDirPath);
		final String destDirCanon = canonicalOrAbs(destDir.getPath());
		boolean anyConflict = false;
		for (File src : mClipboardFiles) {
			String srcCanon = canonicalOrAbs(src.getPath());
			if (src.isDirectory()
					&& (destDirCanon.equals(srcCanon) || destDirCanon.startsWith(srcCanon + File.separator))) {
				Toast_Now("Cannot paste folder into itself");
				return;
			}
			File dst = new File(destDir, src.getName());
			if (dst.exists() && !canonicalOrAbs(dst.getPath()).equals(srcCanon)) {
				anyConflict = true;
			}
		}
		if (anyConflict) {
			new AlertDialog.Builder(this)
					.setTitle("Overwrite existing?")
					.setMessage("One or more items already exist in this folder. Overwrite them?")
					.setPositiveButton("Overwrite", new DialogInterface.OnClickListener() {
						@Override
						public void onClick(DialogInterface dialog, int which) {
							executePaste(destDir);
						}
					})
					.setNegativeButton("Cancel", null)
					.show();
		} else {
			executePaste(destDir);
		}
	}

	private void executePaste(File destDir) {
		int count = 0;
		for (File src : mClipboardFiles) {
			if (!src.exists())
				continue;
			File dst = new File(destDir, src.getName());
			String srcCanon = canonicalOrAbs(src.getPath());
			String dstCanon = canonicalOrAbs(dst.getPath());
			if (srcCanon.equals(dstCanon)) {
				if (mClipboardMode == ClipboardMode.CUT) {
					count++;
					continue;
				} else {
					dst = makeUniqueCopyTarget(destDir, src);
				}
			} else if (dst.exists()) {
				deleteRecursive(dst);
			}
			if (mClipboardMode == ClipboardMode.CUT) {
				if (src.renameTo(dst)) {
					count++;
				} else if (copyRecursive(src, dst) && deleteRecursive(src)) {
					count++;
				}
			} else {
				if (copyRecursive(src, dst)) {
					count++;
				}
			}
		}
		String verb = (mClipboardMode == ClipboardMode.COPY) ? "Copied " : "Moved ";
		mClipboardMode = ClipboardMode.NONE;
		mClipboardFiles.clear();
		mSelectedNames.clear();
		updateList();
		Toast_Now(verb + count + " item(s)");
	}

	// Refs #8 (https://github.com):
	// Auto-number duplicates as "name (1).ext", "name (2).ext", etc. (or "folder
	// (1)" for directories)
	private File makeUniqueCopyTarget(File dir, File src) {
		String name = src.getName();
		String base = name;
		String ext = "";
		if (!src.isDirectory()) {
			int dot = name.lastIndexOf('.');
			if (dot > 0) {
				base = name.substring(0, dot);
				ext = name.substring(dot);
			}
		}
		int n = 1;
		File candidate;
		do {
			candidate = new File(dir, base + " (" + n + ")" + ext);
			n++;
		} while (candidate.exists());
		return candidate;
	}

	private boolean copyRecursive(File src, File dst) {
		if (src.isDirectory()) {
			if (!dst.exists() && !dst.mkdirs())
				return false;
			String[] children = src.list();
			if (children != null) {
				for (String child : children) {
					if (!copyRecursive(new File(src, child), new File(dst, child)))
						return false;
				}
			}
			return true;
		} else {
			InputStream in = null;
			OutputStream out = null;
			try {
				in = new FileInputStream(src);
				out = new FileOutputStream(dst);
				byte[] buf = new byte[8192];
				int len;
				while ((len = in.read(buf)) > 0) {
					out.write(buf, 0, len);
				}
				return true;
			} catch (IOException e) {
				return false;
			} finally {
				Basic.closeStreams(in, out);
			}
		}
	}

	private boolean deleteRecursive(File target) {
		if (target == null || !target.exists())
			return false;
		if (target.isDirectory()) {
			File[] children = target.listFiles();
			if (children != null) {
				for (File child : children) {
					if (!deleteRecursive(child))
						return false;
				}
			}
		}
		return target.delete();
	}

	private void updateList() {
		ArrayList<String> dirs = new ArrayList<String>();
		ArrayList<String> files = new ArrayList<String>();
		File dir = new File(mDirPath);
		String[] entries = dir.list();
		if (entries != null) {
			for (String s : entries) {
				File test = new File(mDirPath, s);
				if (test.isDirectory()) {
					dirs.add(s);
				} else {
					files.add(s);
				}
			}
		}
		Collections.sort(dirs, String.CASE_INSENSITIVE_ORDER);
		Collections.sort(files, String.CASE_INSENSITIVE_ORDER);

		FL.clear();
		mRawNames.clear();

		if (!isAtRoot()) {
			FL.add(GO_UP);
			mRawNames.add(GO_UP);
		}

		for (String d : dirs) {
			FL.add(addDirMark(d));
			mRawNames.add(d);
			if (mSelectedNames.contains(d)) {
				FL.styLists.get(FL.size() - 1).selected = true;
			}
		}
		for (String f : files) {
			FL.add(f);
			mRawNames.add(f);
			if (mSelectedNames.contains(f)) {
				FL.styLists.get(FL.size() - 1).selected = true;
			}
		}

		if (mTvPath != null) {
			mTvPath.setText(getDisplayPath(mDirPath));
		}

		if (mAdapter != null) {
			mAdapter.notifyDataSetChanged();
		}
		updateActionBar();
	}

	private void clearListSelectionHighlights() {
		for (int i = 0; i < FL.styLists.size(); i++) {
			FL.styLists.get(i).selected = false;
		}
		if (mAdapter != null) {
			mAdapter.notifyDataSetChanged();
		}
	}

	private boolean isAtRoot() {
		return canonicalOrAbs(mDirPath).equals(mRootPath);
	}

	private String canonicalOrAbs(String path) {
		File f = new File(path);
		try {
			return f.getCanonicalPath();
		} catch (IOException e) {
			return f.getAbsolutePath();
		}
	}

	private void clearStateAndExit() {
		mSelectedNames.clear();
		mClipboardFiles.clear();
		mClipboardMode = ClipboardMode.NONE;
		Toast_Kill();
		finish();
	}

	@Override
	public void onBackPressed() {
		// System back first cancels active selection or clipboard operation; second
		// press exits
		if (!mSelectedNames.isEmpty() || mClipboardMode != ClipboardMode.NONE) {
			mSelectedNames.clear();
			mClipboardFiles.clear();
			mClipboardMode = ClipboardMode.NONE;
			clearListSelectionHighlights();
			updateActionBar();
			return;
		}
		clearStateAndExit();
	}

	private void Toast_Kill() {
		if (mToast != null) {
			mToast.cancel();
			mToast = null;
		}
	}

	private void Toast_Now(String msg) {
		Toast_Kill();
		mToast = Basic.toaster(this, msg);
	}
}