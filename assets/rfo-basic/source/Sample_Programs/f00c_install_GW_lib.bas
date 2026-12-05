
ARRAY.LOAD options$[], "First install", "Forced re-install"
DIALOG.SELECT choice, options$[], "Install GW lib"

IF choice = 0
  END "Cancelled"
ELSEIF choice = 2
  FILE.DELETE fd, "../source/GW_demo.bas"
  FILE.DELETE fd, "../source/GW.bas"
  FILE.DELETE fd, "GW/jquery.mobile-1.4.5.min.css"
  FILE.DELETE fd, "GW/jquery.mobile-1.4.5.min.js"
  FILE.DELETE fd, "GW/jquery-2.1.1.min.js"
  FILE.DELETE fd, "GW/patternlock/patternLock.css"
  FILE.DELETE fd, "GW/patternlock/patternLock.min.js"
  ? "GW lib, demo, and resources deleted to force re-install"
ENDIF

BYTE.OPEN R, fid, "https://mougino.pages-perso.free.fr/tmp/GW/GW_demo.bas"
BYTE.COPY fid, "../source/GW_demo.bas" : RUN "GW_demo.bas"
