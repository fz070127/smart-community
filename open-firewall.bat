@echo off
echo ========================================
echo   Smart Community - Firewall Setup
echo ========================================
echo.
echo This will open port 8080 in Windows Firewall
echo so other computers on the LAN can access the system.
echo.

netsh advfirewall firewall add rule name="SmartCommunity 8080" dir=in action=allow protocol=TCP localport=8080

if %errorlevel% equ 0 (
    echo.
    echo [OK] Firewall rule added successfully.
    echo [OK] Port 8080 is now open for LAN access.
) else (
    echo.
    echo [ERROR] Failed to add firewall rule.
    echo Please right-click this file and select "Run as administrator".
)

echo.
echo ========================================
echo Access from other computers on the same WiFi/LAN:
echo   http://192.168.0.4:8080/
echo.
echo (If this IP changes, run "ipconfig" in cmd to find your new IPv4 address)
echo ========================================
echo.
pause
