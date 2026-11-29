; Modern per-user Windows installer. The Java runtime and Persian fonts are inside the app image.
#define AppName "MEELANO Manager"
#define AppVersion "1.0.7"
#define AppExe "MEELANO-Factor.exe"

[Setup]
AppId={{A01C4146-E818-4273-8C29-CF70B4E7529B}
AppName={#AppName}
AppVersion={#AppVersion}
AppPublisher=Milad Yaghoobi
AppPublisherURL=https://www.meelano.ir
AppSupportURL=https://www.meelano.ir
DefaultDirName={localappdata}\Programs\MEELANO Manager
DefaultGroupName=MEELANO Manager
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
SetupIconFile=..\src\main\resources\icons\meelano-invoice.ico
UninstallDisplayIcon={app}\{#AppExe}
WizardStyle=modern
WizardImageFile=wizard.bmp
WizardSmallImageFile=wizard-small.bmp
WizardImageStretch=yes
OutputDir=..\build\installer
OutputBaseFilename=MEELANO-Setup-{#AppVersion}
Compression=lzma2
SolidCompression=yes
VersionInfoCompany=Milad Yaghoobi
VersionInfoDescription=MEELANO Manager Setup
VersionInfoProductName=MEELANO Manager
VersionInfoProductVersion={#AppVersion}

[Languages]
Name: "farsi"; MessagesFile: "compiler:Default.isl,Farsi.isl"

[CustomMessages]
farsi.DesktopShortcut=ساخت میانبر برنامه روی دسکتاپ
farsi.LaunchApplication=اجرای میلانو پس از نصب
farsi.CreatorLine=سازنده: Milad Yaghoobi  |  تلفن: 09120219593
farsi.WebsiteLine=www.meelano.ir

[Tasks]
Name: "desktopicon"; Description: "{cm:DesktopShortcut}"; Flags: unchecked

[Files]
Source: "..\build\jpackage\MEELANO-Factor\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\MEELANO Manager"; Filename: "{app}\{#AppExe}"
Name: "{autodesktop}\MEELANO Manager"; Filename: "{app}\{#AppExe}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#AppExe}"; Description: "{cm:LaunchApplication}"; Flags: nowait postinstall skipifsilent

[Code]
procedure InitializeWizard;
var
  Creator, Website: TNewStaticText;
begin
  Creator := TNewStaticText.Create(WizardForm);
  Creator.Parent := WizardForm.WelcomePage;
  Creator.Caption := ExpandConstant('{cm:CreatorLine}');
  Creator.Font.Color := $004B7657;
  Creator.Left := ScaleX(180);
  Creator.Top := WizardForm.WelcomePage.ClientHeight - ScaleY(46);
  Creator.AutoSize := True;
  Website := TNewStaticText.Create(WizardForm);
  Website.Parent := WizardForm.WelcomePage;
  Website.Caption := ExpandConstant('{cm:WebsiteLine}');
  Website.Font.Color := $00149AC9;
  Website.Font.Style := [fsBold];
  Website.Left := ScaleX(180);
  Website.Top := WizardForm.WelcomePage.ClientHeight - ScaleY(25);
  Website.AutoSize := True;
end;
