@echo off
setlocal enabledelayedexpansion
:loop
echo Starting server...
java -jar server.jar nogui
if exist restore_backup.txt (
    echo restore_backup.txt found, restoring...
    set /p SLOT=<restore_backup.txt
    echo Restoring slot: !SLOT!
    if exist world rmdir /s /q world
    if exist ..\stalker_quicksaves\!SLOT! (
        xcopy ..\stalker_quicksaves\!SLOT! world /e /i /y
    ) else (
        echo Slot folder !SLOT! not found!
    )
    del restore_backup.txt
) else (
    echo No restore_backup.txt, clean exit.
)
echo Restarting in 5 seconds...
timeout /t 5 /nobreak >nul
goto loop