/****************************************************************************************************

BASIC! is an implementation of the Basic programming language for
Android devices.

Copyright (C) 2010 - 2014 Paul Laughton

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
    along with BASIC!.  If not, see <http://www.gnu.org/licenses/>.

    You may contact the author or current maintainers at http://rfobasic.freeforums.org

*************************************************************************************************/

package com.rfo.hbasic;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import android.R.drawable;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Resources;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.text.style.AbsoluteSizeSpan;
import android.text.Spanned;
import android.text.SpannableString;

/* Called when creating a launcher shortcut.
 * 
 * Code in the Manifest file directs the launcher
 * here for the create task.
 * 
 * Displays the create shortcut form and uses
 * the results to create the shortcut.
 * 
 */

public class LauncherShortcuts extends Activity {
	public static final String EXTRA_LS_FILENAME = "com.rfo.hbasic.fn";
	private EditText theText1;
	private EditText theText2;
	private EditText theText3;
	// Ref: https://github.com/mougino/hbasic/issues/11 - Browse buttons for program and icon selection
	private Button browseProgButton;
	private Button browseIconButton;
	private Button okButton;
	private Button cancelButton;

	private String mAppName = "";			// the launcher shortcut name
	private String mProgPath = "";			// the BASIC! program file name
	private Bitmap mIcon = null;			// the icon bitmap

	private boolean mHaveProgName = false;
	private boolean mHaveIconName = false;
	private boolean mHaveAppName = false;
	private boolean mProgExists = false;
	private boolean mIconExists = false;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);

		// The Intent get action call should be create shortcut.
		// if not, done.

		final Intent intent = getIntent();
		final String action = intent.getAction();

		if (!Intent.ACTION_CREATE_SHORTCUT.equals(action)) {
			finish();
			return;
		}

		// Ref: https://github.com/mougino/hbasic/issues/11 - Ensure Basic paths are initialized early so file pickers work
		ensureBasicPathsInitialized();

		// Set up the form. The form layout is in res.layout.get_sc_parms.xml
		// and res.layout-land.get_sc_parms.xml
		// The OS will choose which layout to use depending upon the
		// device orientation

		setContentView(R.layout.get_sc_parms);
		SetTitle(getResources().getString(R.string.app_name)+" Shortcut");

		theText1 = (EditText) findViewById(R.id.the_text1);		// field for BASIC! program file name
		theText2 = (EditText) findViewById(R.id.the_text2);		// field for icon file name
		theText3 = (EditText) findViewById(R.id.the_text3);		// field for launcher shortcut name

		// Ref: https://github.com/mougino/hbasic/issues/11 - Disable manual input on Program and Icon fields
		theText1.setEnabled(false);
		theText1.setFocusable(false);
		theText2.setEnabled(false);
		theText2.setFocusable(false);

		// Ref: https://github.com/mougino/hbasic/issues/11 - Wire up [...] browse buttons
		browseProgButton = (Button) findViewById(R.id.browse_prog_button);
		browseIconButton = (Button) findViewById(R.id.browse_icon_button);

		browseProgButton.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				File rootDir = new File(Basic.getSourcePath(""));
				showFilePicker(rootDir, rootDir, new String[]{".bas"}, true);
			}
		});

		browseIconButton.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				File rootDir = new File(Basic.getDataPath(""));
				showFilePicker(rootDir, rootDir, new String[]{".png", ".jpg", ".jpeg", ".bmp", ".gif", ".webp"}, false);
			}
		});

		okButton = (Button) findViewById(R.id.ok_button);
		cancelButton = (Button) findViewById(R.id.cancel_button);

		// Act on the dialog button presses

		cancelButton.setOnClickListener(new OnClickListener() {

			public void onClick(View v) {
				finish();
			}
		});

		okButton.setOnClickListener(new OnClickListener() {

			public void onClick(View v) {
				handleOK();
			}
		});

	}

	// Ref: https://github.com/mougino/hbasic/issues/11 - Extracted path initialization so it can be reused by file pickers and handleOK
	private void ensureBasicPathsInitialized() {
		String base = Basic.getFilePath();
		if ((base == null) || base.equals("")) {				// If BASIC! has not been run in a while,
																// then filePath will be an empty string.
																// In this case, establish paths as Basic.java
																// does when it is run.
			String basePath = Settings.getBaseDrive(this);
//			Basic.setFilePaths(basePath);				// doesn't work if no context
			if (basePath.equals("none"))				// -humpty 0456 emulate setFilePaths
			{
				Context cx = getApplicationContext();
				File f = cx.getExternalFilesDir(null);
				basePath = Settings.getParentPath (f);
			}
			Basic.basePath = basePath;
			Basic.AppPath = getResources().getString(R.string.app_path);
			Basic.filePath = new File(basePath, Basic.AppPath).getPath();
		}
	}

	// Ref: https://github.com/mougino/hbasic/issues/11 - Folder-browsing file picker for .bas programs and icon images
	private void showFilePicker(final File rootDir, final File currentDir, final String[] allowedExts, final boolean isProgramPicker) {
		ensureBasicPathsInitialized();

		if (currentDir == null || !currentDir.exists() || !currentDir.isDirectory()) {
			new AlertDialog.Builder(this)
				.setTitle("Error")
				.setMessage("Directory not found: " + (currentDir != null ? currentDir.getAbsolutePath() : ""))
				.setPositiveButton(R.string.ok_button_label, null)
				.show();
			return;
		}

		final List<File> entries = new ArrayList<File>();
		final List<String> labels = new ArrayList<String>();

		// Allow navigating up if inside a subdirectory of rootDir
		boolean hasParent = !currentDir.equals(rootDir) && currentDir.getParentFile() != null;
		if (hasParent) {
			entries.add(currentDir.getParentFile());
			labels.add(".. (Parent folder)");
		}

		File[] rawFiles = currentDir.listFiles();
		if (rawFiles != null) {
			Arrays.sort(rawFiles, new Comparator<File>() {
				@Override
				public int compare(File f1, File f2) {
					if (f1.isDirectory() && !f2.isDirectory()) return -1;
					if (!f1.isDirectory() && f2.isDirectory()) return 1;
					return f1.getName().compareToIgnoreCase(f2.getName());
				}
			});

			for (File f : rawFiles) {
				if (f.isDirectory()) {
					entries.add(f);
					labels.add("[" + f.getName() + "/]");
				} else if (hasAllowedExtension(f.getName(), allowedExts)) {
					entries.add(f);
					labels.add(f.getName());
				}
			}
		}

		// Build relative header path for context
		String relHeader = getRelativePath(rootDir, currentDir);
		String title = (isProgramPicker ? "Select Program" : "Select Icon")
				+ (relHeader.isEmpty() ? "" : " (/" + relHeader + ")");

		new AlertDialog.Builder(this)
			.setTitle(title)
			.setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface dialog, int which) {
					File selected = entries.get(which);
					if (selected.isDirectory()) {
						// Recurse into selected directory or parent directory
						showFilePicker(rootDir, selected, allowedExts, isProgramPicker);
					} else {
						String relPath = getRelativePath(rootDir, selected);
						if (isProgramPicker) {
							theText1.setText(relPath);
							// Ref: https://github.com/mougino/hbasic/issues/11 - Copy .bas filename without extension into Shortcut Name
							String fileName = selected.getName();
							int dotIdx = fileName.lastIndexOf('.');
							String nameWithoutExt = (dotIdx > 0) ? fileName.substring(0, dotIdx) : fileName;
							theText3.setText(nameWithoutExt);
						} else {
							theText2.setText(relPath);
						}
					}
				}
			})
			.setNegativeButton(R.string.cancel_button_label, null)
			.show();
	}

	// Ref: https://github.com/mougino/hbasic/issues/11 - Helper to validate file extensions case-insensitively
	private boolean hasAllowedExtension(String fileName, String[] allowedExts) {
		String lower = fileName.toLowerCase(Locale.ROOT);
		for (String ext : allowedExts) {
			if (lower.endsWith(ext)) {
				return true;
			}
		}
		return false;
	}

	// Ref: https://github.com/mougino/hbasic/issues/11 - Helper to get path relative to source/ or data/ root
	private String getRelativePath(File rootDir, File target) {
		String rootPath = rootDir.getAbsolutePath();
		String targetPath = target.getAbsolutePath();
		if (targetPath.equals(rootPath)) {
			return "";
		}
		if (targetPath.startsWith(rootPath + File.separator)) {
			return targetPath.substring(rootPath.length() + 1);
		}
		return target.getName();
	}

//		 Do not allow exiting the form by BACK key press
//		 The dialog has a Cancel key for that purpose
//	-humpty: Actually, we will allow BACK key to finish by default.

	private void handleOK() {

		// The user has pressed OK

		// Ref: https://github.com/mougino/hbasic/issues/11 - Use shared path initialization helper
		ensureBasicPathsInitialized();

		String progFileName = theText1.getText().toString().trim();	// the BASIC! program file name
		String iconFileName = theText2.getText().toString().trim();	// the icon bitmap file name
		String appName = theText3.getText().toString().trim();		// the launcher shortcut name

		mHaveProgName = (progFileName != null && !progFileName.equals(""));
		mHaveIconName = (iconFileName != null && !iconFileName.equals(""));
		mHaveAppName = (appName != null && !appName.trim().equals(""));

		String progPath="";
//~		if (Basic.isAPK) progPath = progFileName;	// unreliable since Basic might not be initialised
		boolean isAPK = getResources().getBoolean(R.bool.is_apk);	// -humpty 0290
		if (isAPK) progPath = progFileName;			// dont prefix sourcePath for APK
		else progPath = mHaveProgName ? Basic.getSourcePath(progFileName) : "";

		String iconPath = mHaveIconName ? Basic.getDataPath(iconFileName) : "";

		mProgExists = mHaveProgName && new File(progPath).exists();
		mIconExists = mHaveIconName && new File(iconPath).exists();

		mAppName = appName;
		mProgPath = progPath;
		mIcon = mIconExists ? BitmapFactory.decodeFile(iconPath) : null;	// get the actual bitmap

		if (isAPK) { setupShortcut(); return; }			// no warnings for APK
		if (mHaveAppName && mProgExists && (mIcon != null)) {
			setupShortcut();									// go finish the shortcut setup
		} else {
			showWarning();
		}
		return;
	}

	private void setupShortcut(){

		Intent shortcutIntent = new Intent(Intent.ACTION_MAIN);		// tells launcher what to launch
		shortcutIntent.setClassName(this, Basic.class.getName());	// which is Basic.java

		shortcutIntent.putExtra(EXTRA_LS_FILENAME, mProgPath);		// use the full path for the program to load

		shortcutIntent.setAction(Intent.ACTION_MAIN);

		shortcutIntent.setFlags(
//								  Intent.FLAG_ACTIVITY_SINGLE_TASK // no such thing
								 Intent.FLAG_ACTIVITY_CLEAR_TASK
								| Intent.FLAG_ACTIVITY_NEW_TASK
//								 Intent.FLAG_ACTIVITY_CLEAR_TOP
//								| Intent.FLAG_ACTIVITY_SINGLE_TOP
//								| Intent.FLAG_ACTIVITY_NO_HISTORY
								);

		if (android.os.Build.VERSION.SDK_INT < 26)
		{
			Intent intent = new Intent();
			intent.putExtra(Intent.EXTRA_SHORTCUT_INTENT, shortcutIntent);
			intent.putExtra(Intent.EXTRA_SHORTCUT_NAME, mAppName);		// set the title
			intent.putExtra(Intent.EXTRA_SHORTCUT_ICON, mIcon);			// set the icon bitmap
			setResult(RESULT_OK, intent);								// tell caller all is ok
			finish();
			return;
		}

		Icon icon = mIcon!=null ? Icon.createWithBitmap(mIcon)
					:Icon.createWithResource (this, android.R.mipmap.sym_def_app_icon)
					; // R.drawable.icon
		ShortcutInfo pinShortcutInfo =
		new ShortcutInfo.Builder(this, mAppName)
			.setIcon(icon)
			.setShortLabel(mAppName)
			.setIntent(shortcutIntent)
			.build();
		ShortcutManager sm = getSystemService(ShortcutManager.class);
		sm.requestPinShortcut(pinShortcutInfo, null);
		finish();
	}

	private void showWarning() {
		final String prefix = "  ";
		final String defIconMsg = "\n    (shortcut will use default Android icon)\n";
		final TextView text = new EditText(this);
		final Resources res = getResources();

		String msg = "";
		if (!mHaveProgName) { msg += prefix + res.getText(R.string.no_prog_name) + '\n'; }
		if (!mHaveIconName) { msg += prefix + res.getText(R.string.no_icon_name) + defIconMsg; }
		if (!mHaveAppName) { msg += prefix + res.getText(R.string.no_shortcut_name) + '\n'; }
		if (mHaveProgName && !mProgExists) { msg += prefix + res.getText(R.string.no_prog_file) + '\n'; }
		if (mHaveIconName && !mIconExists) { msg += prefix + res.getText(R.string.no_icon_file) + defIconMsg; }
		if (mIconExists && (mIcon == null)) { msg += prefix + res.getText(R.string.no_icon) + defIconMsg; }
		msg += "\n" + res.getText(R.string.instr_1) + '\n' + res.getText(R.string.instr_2);
		text.setText(msg);

		new AlertDialog.Builder(this)
			.setCancelable(true)
			.setTitle("Warning")
			.setView(text)
			.setPositiveButton(R.string.ok_button_label, new DialogInterface.OnClickListener() {
					public void onClick(DialogInterface dlg, int id) {
						setupShortcut();
					}
				})
			.setNegativeButton(R.string.cancel_button_label, new DialogInterface.OnClickListener() {
					public void onClick(DialogInterface dlg, int id) {
					}
				})
			.setOnCancelListener(new DialogInterface.OnCancelListener() {
					public void onCancel(DialogInterface dlg) {
					}
				})
			.create().show();
	}//_showWarning

	public void SetTitle (String title)
	{
		SpannableString ss = new SpannableString(title);

		DisplayMetrics dms = getResources().getDisplayMetrics();
		float pix	= TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 160, dms);
		float DensityDpiSF= pix/160.0f;
		ss.setSpan (new AbsoluteSizeSpan ((int)(20.0f * DensityDpiSF)),
				0,ss.length(), Spanned.SPAN_INCLUSIVE_EXCLUSIVE);
		getActionBar().setTitle(ss);
	}//_SetTitle
}//_LauncherShortcuts
