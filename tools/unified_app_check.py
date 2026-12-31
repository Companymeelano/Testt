#!/usr/bin/env python3
"""Guardrails for the signed all-in-one Milano application and its install identity."""
from pathlib import Path
import re
import struct
import sys
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
errors = []

def need(condition, description):
    if not condition:
        errors.append(description)

build = (ROOT / 'app/build.gradle').read_text(encoding='utf-8')
main = (ROOT / 'app/src/main/java/ir/meelano/android/MainActivity.java').read_text(encoding='utf-8')
sql_config = (ROOT / 'app/src/main/java/ir/meelano/android/SqlConnectionConfig.java').read_text(encoding='utf-8')
sql_setup_dialog = (ROOT / 'app/src/main/java/ir/meelano/android/SqlConnectionSetupDialog.java').read_text(encoding='utf-8')
tax_activity = (ROOT / 'app/src/main/java/ir/meelano/android/MeelanoTaxActivity.java').read_text(encoding='utf-8')
access_policy = (ROOT / 'app/src/main/java/ir/meelano/android/MeelanoAccessPolicy.java').read_text(encoding='utf-8')
access_policy_test = (ROOT / 'app/src/test/java/ir/meelano/android/MeelanoAccessPolicyTest.java').read_text(encoding='utf-8')
base_edition = (ROOT / 'app/src/main/res/values/edition.xml').read_text(encoding='utf-8')
unified_edition_path = ROOT / 'app/src/unified/res/values/edition.xml'
unified_strings_path = ROOT / 'app/src/unified/res/values/strings.xml'
workflow = (ROOT / '.github/workflows/build-apk.yml').read_text(encoding='utf-8')

need("unified {" in build and "applicationId 'ir.meelano.visitor'" in build,
     'Gradle flavor unified باید شناسهٔ اصلی ir.meelano.visitor را نگه دارد')
need("versionCode 211" in build and "versionName '7.0.11'" in build,
     'کد/نام نسخهٔ انتشار باید پس از نسخهٔ نصب‌شده افزایش یابد')
need('meelano_unified_edition">false' in base_edition,
     'مقدار پیش‌فرض edition یکپارچه باید برای flavorهای دیگر خاموش بماند')
for flavor in ('visitor', 'unified', 'manager', 'staff', 'store', 'tax'):
    merged_value = None
    for source_set in ('main', flavor):
        values_root = ROOT / 'app/src' / source_set / 'res'
        if not values_root.exists():
            continue
        for values_dir in sorted(values_root.glob('values*')):
            for resource_file in sorted(values_dir.glob('*.xml')):
                try:
                    resource_root = ET.parse(resource_file).getroot()
                except ET.ParseError as exc:
                    errors.append('%s XML منبع قابل‌خواندن نیست: %s' % (resource_file.relative_to(ROOT), exc))
                    continue
                for item in resource_root.findall('bool'):
                    if item.get('name') == 'meelano_unified_edition':
                        merged_value = (item.text or '').strip().lower()
    expected_value = 'true' if flavor == 'unified' else 'false'
    need(merged_value == expected_value,
         'R.bool.meelano_unified_edition باید برای flavor %s در منابع نهایی مقدار %s داشته باشد' %
         (flavor, expected_value))
need(unified_edition_path.exists(), 'منابع اختصاصی flavor یکپارچه موجود نیست')
if unified_edition_path.exists():
    text = unified_edition_path.read_text(encoding='utf-8')
    need('meelano_unified_edition">true' in text and 'meelano_manager_edition">false' in text,
         'flavor یکپارچه باید نقش دسترسی جامع را روشن کند اما از skin اجباری مدیر استفاده نکند')
need(unified_strings_path.exists(), 'برچسب اصلی برنامهٔ یکپارچه موجود نیست')
if unified_strings_path.exists():
    text = unified_strings_path.read_text(encoding='utf-8')
    need('<string name="app_name">میلانو</string>' in text,
         'نام نمایشی flavor یکپارچه باید برند میلانو را نشان دهد')
need((ROOT / 'app/src/main/res/mipmap-mdpi/ic_launcher.png').exists(),
     'آیکون پایه برای flavorهای دیگر پیدا نشد')

need('private static final String UNIFIED_DEFAULT_THEME = "studio_night"' in main
     and 'if (UNIFIED_EDITION) return UNIFIED_DEFAULT_THEME;' in main
     and 'return "azure_diamond";' in main,
     'تم استودیو باید پیش‌فرض flavor یکپارچه باشد و پیش‌فرض flavor ویزیتور جدا حفظ شود')
need('"studio_night".equals(id)' in main
     and '"studio_day".equals(id)' in main
     and 'if (UNIFIED_EDITION) return systemDarkMode() ? "studio_night" : "studio_day";' in main
     and 'addThemeOption(box, dialog, "studio_night"' in main
     and 'addThemeOption(box, dialog, "studio_day"' in main
     and 'meelano_studio_theme_v1' in main,
     'تم‌های روز/شب میلانو باید قابل انتخاب باشند و مهاجرت پیش‌فرض فقط به APK یکپارچه محدود بماند')
need('GOLD_2 = mix(GOLD, Color.WHITE, 0.32f)' in main
     and 'if (!"studio_night".equals(id) && !"studio_day".equals(id))' in main
     and 'MeelanoLuxe.I.BRAND_BOX' in main
     and 'MeelanoLuxe.medallion(uiHost, heroIcon, GOLD, 50)' in main
     and 'MeelanoLuxe.icon(uiHost, unifiedDockIcon(key), active ? GOLD : MUTED' in main
     and 'contrastRatio(color, dark) >= contrastRatio(color, Color.WHITE)' in main,
     'پالت استودیو باید دو‌رنگ و خوانا بماند و آیکن وکتوری اختصاصی در هدر، داک و اقدام‌ها استفاده شود')
luxe = (ROOT / 'app/src/main/java/ir/meelano/android/MeelanoLuxe.java').read_text(encoding='utf-8')
need('BRAND_BOX' in luxe and 'case BRAND_BOX:' in luxe,
     'آیکن وکتوری اختصاصی جعبهٔ رو به رشد میلانو در MeelanoLuxe تعریف نشده')

unified_res = ROOT / 'app/src/unified/res'
colors = (unified_res / 'values/colors.xml').read_text(encoding='utf-8')
styles = (unified_res / 'values/styles.xml').read_text(encoding='utf-8')
need('<color name="meelano_navy">#070E16</color>' in colors
     and '<color name="meelano_emerald">#1FC889</color>' in colors
     and '<color name="meelano_gold">#D7B15C</color>' in colors
     and '@color/meelano_emerald' in styles
     and 'android:windowLightStatusBar">false' in styles,
     'پالت emerald/gold و تنظیمات نوار وضعیت flavor یکپارچه باید در منابع تعریف شوند')
need((unified_res / 'drawable/ic_launcher_monochrome.xml').exists()
     and '@drawable/ic_launcher_monochrome' in (unified_res / 'mipmap-anydpi-v26/ic_launcher.xml').read_text(encoding='utf-8'),
     'لایهٔ monochrome آیکون تطبیقی باید به نشان تازهٔ میلانو وصل باشد')
launcher_art = unified_res / 'drawable-nodpi/ic_launcher_art.png'
need(launcher_art.exists(), 'اثر هنری launcher میلانو در flavor یکپارچه وجود ندارد')
if launcher_art.exists():
    data = launcher_art.read_bytes()
    valid_png = len(data) >= 24 and data[:8] == b'\x89PNG\r\n\x1a\n' and data[12:16] == b'IHDR'
    dimensions = struct.unpack('>II', data[16:24]) if valid_png else (0, 0)
    need(valid_png and dimensions == (1024, 1024), 'اثر هنری launcher باید PNG سالم ۱۰۲۴×۱۰۲۴ باشد')

foreground = unified_res / 'drawable/ic_launcher_foreground.xml'
adaptive = unified_res / 'mipmap-anydpi-v26/ic_launcher.xml'
round_adaptive = unified_res / 'mipmap-anydpi-v26/ic_launcher_round.xml'
need(foreground.exists() and '@drawable/ic_launcher_art' in foreground.read_text(encoding='utf-8'),
     'لایهٔ foreground باید به اثر هنری launcher میلانو وصل باشد')
for path in (adaptive, round_adaptive):
    need(path.exists() and '@drawable/ic_launcher_foreground' in path.read_text(encoding='utf-8')
         and '@color/milano_launcher_background' in path.read_text(encoding='utf-8'),
         'آیکون adaptive (%s) به منابع یکپارچه وصل نیست' % path.name)
expected_sizes = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}
# The visitor/base resources are inherited by the specialist editions unless overridden;
# each edition still needs a complete, correctly sized legacy icon set and its own artwork.
for flavor in ('main', 'unified', 'manager', 'staff', 'store', 'tax'):
    flavor_res = ROOT / 'app/src' / flavor / 'res'
    art_path = flavor_res / 'drawable-nodpi/ic_launcher_art.png'
    art_valid = art_path.exists()
    if art_valid:
        data = art_path.read_bytes()
        art_valid = len(data) >= 24 and data[:8] == b'\x89PNG\r\n\x1a\n' and data[12:16] == b'IHDR'
        if art_valid:
            width, height = struct.unpack('>II', data[16:24])
            art_valid = width > 0 and width == height
            if flavor == 'unified':
                art_valid = art_valid and (width, height) == (1024, 1024)
    need(art_valid, '%s flavor باید artwork لانچر PNG مربعی معتبر داشته باشد' % flavor)
    for density, size in expected_sizes.items():
        for filename in ('ic_launcher.png', 'ic_launcher_round.png'):
            path = flavor_res / ('mipmap-%s' % density) / filename
            valid = path.exists()
            if valid:
                data = path.read_bytes()
                valid = len(data) >= 24 and data[:8] == b'\x89PNG\r\n\x1a\n' and data[12:16] == b'IHDR'
                if valid:
                    valid = struct.unpack('>II', data[16:24]) == (size, size)
            need(valid, '%s/%s/%s باید PNG سالم %d×%d باشد' % (flavor, density, filename, size, size))
need('private int appLogoResource()' in main
     and 'UNIFIED_EDITION ? R.drawable.ic_launcher_art : R.drawable.meelano_3d' in main
     and main.count('setImageResource(appLogoResource())') >= 3,
     'فقط flavor یکپارچه باید از artwork جدید استفاده کند و نشان flavorهای دیگر ثابت بماند')
need('data.logoResource = appLogoResource()' in main and 'data.brandName = publicBrandText("پخش درخشان")' in main,
     'گزارش PDF flavor یکپارچه باید برند و artwork میلانو داشته باشد')
need('subtitle.setText(publicBrandText(UNIFIED_EDITION ? "ورود امن میلانو"' in main
     and 'TextView h = text(UNIFIED_EDITION ? "ورود به میلانو"' in main,
     'صفحهٔ ورود flavor یکپارچه نباید به‌اشتباه «ورود ویزیتور» را عنوان کند')
need('private boolean UNIFIED_EDITION' in main and 'R.bool.meelano_unified_edition' in main,
     'پرچم برنامهٔ یکپارچه در MainActivity خوانده نمی‌شود')
need('if (UNIFIED_EDITION) MANAGER_EDITION = true' not in main,
     'نسخهٔ یکپارچه نباید skin و صفحهٔ مدیر را برای همهٔ نقش‌ها اجباری کند')
need('if (MANAGER_EDITION || UNIFIED_EDITION)' in main and 'warehousePages' in main
     and 'MeelanoAccessPolicy.unifiedHomePage(currentAccessRole(), isFullAccessUser())' in main,
     'صفحهٔ آغاز و مسیر انبار باید بر اساس نقش داخل همان APK یکپارچه انتخاب شود')
need('add(p, "warehouse", "products", "product_detail", "showcase")' in access_policy,
     'نقش انباردار باید دسترسی پیش‌فرض محدود و مشخص به ماژول انبار داشته باشد')
production = ROOT / 'app/src/main/java/ir/meelano/android/ProductionActivity.java'
production_manifest = (ROOT / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
need(production.exists(), 'صفحهٔ تولید در سورس اصلی APK یکپارچه موجود نیست')
need('android:name=".ProductionActivity" android:exported="false"' in production_manifest,
     'صفحهٔ تولید باید در APK یکپارچه باشد اما از برنامه‌های دیگر قابل فراخوانی نباشد')
need('private void openManagerProduction()' in main and 'ProductionActivity.class' in main
     and 'canUsePermission("production")' in main and '{"production", "مشاهده و ثبت تولید"' in main,
     'تولید باید مجوز مستقل و کنترل‌شده برای حساب مدیر داشته باشد')
need('private boolean unifiedEditionPermissionAllowed(String key)' in main,
     'فهرست مسیرهای مجاز برنامهٔ یکپارچه وجود ندارد')
need('if (UNIFIED_EDITION)' in main and 'MeelanoAccessPolicy.allows(currentAccessRole(), currentPermissionSet(), permission)' in main,
     'دسترسی‌های نقش و مجوزهای حساب در نسخهٔ یکپارچه اعمال نمی‌شود')
need('visitorEditionPermissionAllowed(k)' in main and 'managerEditionPermissionAllowed(k)' in main,
     'سطح دسترسی فروش/ویزیت و مسیرهای مدیریتیِ برنامهٔ اصلی در flavor یکپارچه به‌درستی ترکیب نشده‌اند')
need('MeelanoAccessPolicy.legacyDefaultPermissions(role)' in main
     and 'MeelanoAccessPolicy.defaultPermissions(role)' in main,
     'بازطراحی نقش‌ها نباید پیش‌فرض flavorهای جداگانه را تغییر دهد')
need('MeelanoAccessPolicy.explicitPermissionCsv(selected)' in main
     and 'EXPLICIT_NO_PERMISSIONS' in access_policy
     and 'MeelanoAccessPolicy.parsePermissions(raw)' in main,
     'انتخاب «هیچ‌کدام» باید از ارث‌بری پیش‌فرض نقش جدا بماند')
need('"diagnostics".equals(permission[0])' in main
     and 'static Set<String> defaultPermissions' in access_policy
     and 'manager_analytics", "diagnostics"' in access_policy
     and 'return MeelanoAccessPolicy.permissionForPage(page);' in main
     and '"diagnostics".equals(MeelanoAccessPolicy.permissionForPage("diagnostics"))' in access_policy_test,
     'مسیر عیب‌یابی باید به همان مجوز مشخص flavor یکپارچه نگاشت شود و در پیش‌فرض مدیر باشد')
diag_run_start = main.find('    private void runComprehensiveDiagnostics(int generation, String diagnosticOwner) {')
diag_endpoints_start = main.find('    private List<DiagnosticEndpoint> configuredSqlDiagnosticEndpoints() throws Exception {')
diag_endpoints_end = main.find('\n    private ', diag_endpoints_start + 1) if diag_endpoints_start >= 0 else -1
diag_runner = main[diag_run_start:diag_endpoints_start] if diag_run_start >= 0 and diag_endpoints_start > diag_run_start else ''
diag_endpoints = main[diag_endpoints_start:diag_endpoints_end] if diag_endpoints_start >= 0 and diag_endpoints_end > diag_endpoints_start else ''
diag_open_start = main.find('    private Connection openConnection() throws Exception {')
diag_open_end = main.find('\n    /** Fail in ~3s', diag_open_start) if diag_open_start >= 0 else -1
diag_open_connection = main[diag_open_start:diag_open_end] if diag_open_start >= 0 and diag_open_end > diag_open_start else ''
need('configuredSqlDiagnosticEndpoints()' in diag_runner
     and 'MeelanoServerEndpoint.socketHost(target.host)' in diag_runner
     and 'SqlConnectionConfig.endpoints(this)' in diag_endpoints
     and 'configuredSqlHost()' in diag_endpoints and 'configuredSqlPort()' in diag_endpoints
     and 'MeelanoServerEndpoint.jdbcHost(host)' in diag_open_connection,
     'عیب‌یابی باید مسیرهای معتبر LAN/WAN را بیازماید و socket/IPv6 را از همان تنظیم اتصال برنامه بگیرد')
need('if (UNIFIED_EDITION && !canUsePermission("server_endpoint"))' in main,
     'تنظیم آدرس سرور در flavor یکپارچه باید پشت مجوز باشد')
claim_start = sql_config.find('static boolean claimStartupSetupPrompt(Context context)')
claim_end = sql_config.find('\n    static boolean startupSetupPending(Context context)', claim_start)
claim_body = sql_config[claim_start:claim_end] if claim_start >= 0 and claim_end > claim_start else ''
need('maybeShowInitialSqlSetup(getIntent());' in main
     and 'private void maybeShowInitialSqlSetup(Intent intent)' in main
     and 'claimStartupSetupPrompt(this)' in main
     and 'startupSetupPending(this)' in main
     and 'static boolean hasUsableProfile(Context context)' in sql_config
     and 'shouldShowStartupSetupPrompt(alreadyPrompted, usableProfile)' in claim_body
     and 'hasUsableProfile(app)' in claim_body
     and 'putBoolean(KEY_STARTUP_SETUP_PENDING, false)' in claim_body,
     'راه‌اندازی آغازین باید قبل از ورود فقط برای پروفایل فاقد اتصال قابل‌استفاده prompt بدهد و پرچم تعویقِ پروفایل سالم را پاک کند')
need((ROOT / 'app/src/test/java/ir/meelano/android/SqlConnectionConfigTest.java').exists()
     and 'startupSetupPromptIsSuppressedForUsableProfilesAndAfterDeferral' in
         (ROOT / 'app/src/test/java/ir/meelano/android/SqlConnectionConfigTest.java').read_text(encoding='utf-8'),
     'شرط جلوگیری از prompt تکراری باید آزمون واحد داشته باشد')
open_start = main.find('    private Connection openConnection() throws Exception {')
open_end = main.find('\n    /** Fail in ~3s', open_start) if open_start >= 0 else -1
open_connection = main[open_start:open_end] if open_start >= 0 and open_end > open_start else ''
need('.setNegativeButton("بعداً", null)' in sql_setup_dialog
     and 'SqlConnectionConfig.startupSetupPending(this)' in main
     and 'sqlSetup.setOnClickListener(v -> showSqlConnectionSetup(null, false))' in main
     and 'if (SqlConnectionConfig.hasSavedProfile(this))' in open_connection
     and 'String host = configuredSqlHost();' in open_connection,
     'مسیر آفلاین باید امکان ردکردن wizard، بازگشت به میان‌بر تنظیمات و fallback امن قدیمی بدون پروفایل را حفظ کند')
need('if (isUnifiedEdition(activity)) showDualAddressSetup(activity, onSaved);' in sql_setup_dialog
     and 'else showSingleAddressSetup(activity, onSaved);' in sql_setup_dialog
     and 'نشانی داخل شبکه (LAN)' in sql_setup_dialog
     and 'نشانی اینترنتی (WAN)' in sql_setup_dialog
     and 'خودکار؛ داخلی سپس عمومی' in sql_setup_dialog
     and 'discoverLocalServers()' in sql_setup_dialog,
     'ویزارد اولیه باید IP داخلی/عمومی، مسیر خودکار و کشف سرور محلی را ارائه کند')
need('KEY_LAN_HOST' in sql_config and 'KEY_WAN_HOST' in sql_config
     and 'saveVerifiedPair(' in sql_config and 'validEndpointPair(' in sql_config
     and 'markStartupSetupComplete(edit)' in sql_config,
     'هر دو IP باید در یک پروفایل دیتابیس معتبر و با رمز ذخیره‌شدهٔ امن نگه‌داری شوند')
need('R.bool.meelano_unified_edition' in tax_activity
     and 'SqlConnectionConfig.hasSavedProfile(this)' in tax_activity
     and 'MainActivity.backgroundConnection(getApplicationContext())' in tax_activity,
     'ماژول مودیان flavor یکپارچه باید از پروفایل مشترک و مسیرهای LAN/WAN استفاده کند')
need('if (UNIFIED_EDITION) return catalog;' in main
     and '!"diagnostics".equals(permission[0]) && !"server_endpoint".equals(permission[0])' in main,
     'مجوزهای جدید عیب‌یابی/سرور نباید به flavorهای دیگر نشت کنند')
for method, state in (('decideAdvance', "status=N'pending'"),
                      ('decideMission', "manager_status=N'pending'"),
                      ('decideIncomplete', "status=N'open'")):
    begin = main.find('    private void %s(' % method)
    brace = main.find('{', begin) if begin >= 0 else -1
    depth, cursor = 0, brace
    while cursor >= 0 and cursor < len(main):
        if main[cursor] == '{': depth += 1
        elif main[cursor] == '}':
            depth -= 1
            if depth == 0: break
        cursor += 1
    body = main[begin:cursor + 1] if begin >= 0 and cursor > begin else ''
    need('canUsePermission("manager_approvals")' in body and state in body
         and 'executeUpdate() > 0 ? "updated" : "stale"' in body,
         '%s باید دوباره مجوز و pending بودن ردیف را هنگام ثبت تصمیم بررسی کند' % method)
need('"dashboard".equals(permission) && !isFullAccessUser()' not in main
     and 'containsAll(permissionSet(allPermissionString()))' in main
     and 'MeelanoAccessPolicy.allows(currentAccessRole(), currentPermissionSet(), permission)' in main,
     'داشبورد مدیریتی باید با مجوز صریح همان حساب کنترل شود و نقش مدیر محدودشده نباید دسترسی کامل بگیرد')
need('private boolean canAdminChat()' in main and 'canUsePermission("management_access")' in main,
     'مدیریت گفتگو باید از مجوز مدیریت همان حساب پیروی کند')
need('private int visitorDefaultPriceGroup(Connection c)' in main
     and 'DefaultPriceGrp' in main and 'DeviceSettings' in main
     and 'AtiranVisitorPricePolicy.priceColumn(priceGroup)' in main
     and 'dbo.[forosh_price]' in main and 'COALESCE(prx.price1,0)' in main,
     'نرخ ویزیتور باید از گروه واقعی DefaultPriceGrp انتخاب شود و به قیمت عمومی سقوط نکند')
need((ROOT / 'app/src/test/java/ir/meelano/android/AtiranVisitorPricePolicyTest.java').exists(),
     'آزمون نگاشت گروه قیمت ویزیتور ۱ تا ۵ موجود نیست')
need('MANAGER_EDITION && !UNIFIED_EDITION && !profile.explicit' not in main
     and 'resolveHeuristicAccessRole' in main
     and 'MeelanoAccessPolicy.fallbackRole(visitorId != null && visitorId > 0)' in main,
     'هیچ نقش مدیر موقت/ضمنی نباید از flavor یا نبود پروفایل به حساب نسبت داده شود')
need('MANAGER_EDITION && !UNIFIED_EDITION && ("visitor_dashboard"' in main,
     'مسیرهای فروش/ویزیت در برنامهٔ یکپارچه به خانهٔ مدیر بازنویسی می‌شوند')
need('"فروش و ویزیت"' in main and '"امور سازمانی و ابزارها"' in main,
     'خانهٔ «بیشتر» نسخهٔ یکپارچه لینک‌های فروش و ماژول‌های سازمانی را ندارد')
updater = (ROOT / 'app/src/main/java/ir/meelano/android/MeelanoAppUpdater.java').read_text(encoding='utf-8')
manifest = (ROOT / 'app/src/main/java/ir/meelano/android/MeelanoUpdateManifest.java').read_text(encoding='utf-8')
need('MeelanoAppUpdater.check(this, manual' in main and 'MeelanoAppUpdater.pending(this)' in main,
     'برنامهٔ یکپارچه به بررسی و وضعیت به‌روزرسانی متصل نیست')
need('raw.githubusercontent.com/Companymeelano/Testt/arena/3a131779-testt/dist/latest-unified.json' in manifest,
     'فید به‌روزرسانی باید از همان شاخهٔ انتشار نسخهٔ یکپارچه خوانده شود')
need('expectedArtifactPath.equals(download.getPath())' in manifest
     and 'RELEASE_DOWNLOAD_BASE_PATH' in manifest,
     'لینک دریافت باید به همان شاخه و فایل نسخه‌مند APK محدود شود')
need('raw.githubusercontent.com' in updater and 'current.getUserInfo() != null' in updater,
     'دریافت APK باید میزبان و redirectهای ناامن را رد کند')
need('"url":"https://raw.githubusercontent.com/Companymeelano/Testt/arena/3a131779-testt/dist/MEELANO-v7.0.11-release.apk"' in workflow,
     'فید ساخت باید URL دانلود APK را برای به‌روزرسانی داخل برنامه ارائه کند')
need('MessageDigest.getInstance("SHA-256")' in updater and 'getPackageArchiveInfo' in updater,
     'تمامیت فایل APK و مشخصات بسته پیش از نصب بررسی نمی‌شود')
need('signerDigests' in updater and 'RELEASE_SIGNER_SHA256' in updater,
     'گواهی امضای APK با گواهی نصب فعلی/مورد انتظار تطبیق داده نمی‌شود')
release_types_start = build.find('    buildTypes {')
release_block_start = build.find('        release {', release_types_start)
release_block_end = build.find('\n        }\n    }', release_block_start) if release_block_start >= 0 else -1
release_block = build[release_block_start:release_block_end] if release_block_start >= 0 and release_block_end > release_block_start else ''
debug_start = build.find('        debug {', release_types_start)
debug_end = build.find('\n        }', debug_start) if debug_start >= 0 else -1
debug_block = build[debug_start:debug_end] if debug_start >= 0 and debug_end > debug_start else ''
default_start = build.find('    defaultConfig {')
default_end = build.find('\n    }', default_start) if default_start >= 0 else -1
default_block = build[default_start:default_end] if default_start >= 0 and default_end > default_start else ''
need('BuildConfig.MEELANO_RELEASE_SIGNER_SHA256' in manifest
     and "def releaseSignerBuildConfigValue = '\"' + releaseSignerSha256 + '\"'" in build
     and "buildConfigField 'String', 'MEELANO_RELEASE_SIGNER_SHA256', releaseSignerBuildConfigValue" in release_block
     and "buildConfigField 'String', 'MEELANO_RELEASE_SIGNER_SHA256', '\"\"'" in debug_block
     and 'MEELANO_RELEASE_SIGNER_SHA256' not in default_block,
     'BuildConfig باید فقط در Release fingerprint چرخیده را pin کند و Debug را بدون pin امن بسازد')
need('ACTION_MANAGE_UNKNOWN_APP_SOURCES' in updater and 'ACTION_VIEW' in updater,
     'جریان مجوز نصب و تحویل امن APK به Android وجود ندارد')
need('REQUEST_INSTALL_PACKAGES' in (ROOT / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8'),
     'مجوز درخواست نصب APK در Manifest تعریف نشده است')
need((ROOT / 'app/src/test/java/ir/meelano/android/MeelanoUpdateManifestTest.java').exists(),
     'تست‌های واحد اعتبارسنجی فید به‌روزرسانی موجود نیست')

need('assembleUnifiedRelease' in workflow, 'CI مسیر دستیِ ساخت نسخهٔ Release برنامهٔ اصلی را ندارد')
need('MEELANO_RELEASE_KEYSTORE_BASE64' in workflow
     and 'secrets.MEELANO_RELEASE_KEYSTORE_BASE64' in workflow
     and 'secrets.MEELANO_RELEASE_STORE_PASSWORD' in workflow
     and 'secrets.MEELANO_RELEASE_KEY_ALIAS' in workflow
     and 'secrets.MEELANO_RELEASE_KEY_PASSWORD' in workflow,
     'کلید Release و گذرواژه‌ها باید فقط از Secretهای Actions تأمین شوند')
need('unzip -p Test.zip' not in workflow and 'derakhshan-install' not in workflow
     and 'confirm_installation_migration' in workflow,
     'CI نباید از کلید/گذرواژهٔ آرشیوِ افشاشده استفاده کند و باید مهاجرت نصب را صریحاً تأیید کند')
need('releaseSigningReady' in build and 'validateReleaseSigning' in build
     and 'debug-key fallback is disabled' in build,
     'Gradle باید بدون کلید Release کامل از تولید APK انتشار جلوگیری کند')
signing_example = (ROOT / 'keystore.properties.example').read_text(encoding='utf-8')
need('REPLACE_WITH_LOCAL_SECRET' in signing_example
     and '/absolute/path/to/rotated-release.p12' in signing_example
     and 'MEELANO_SIGNING_CERT_SHA256' in signing_example,
     'نمونهٔ تنظیم signing باید placeholder امن و فقط کلید چرخش‌یافته را نشان دهد')
need("ir.meelano.visitor' versionCode='211' versionName='7.0.11'" in workflow,
     'CI هویت package/version فایل نهایی را کنترل نمی‌کند')
need('apksigner" verify --verbose --print-certs' in workflow,
     'CI امضای APK تحویلی را راستی‌آزمایی نمی‌کند')
need('MEELANO_RELEASE_CERT_SHA256' in workflow and 'EXPECTED_SIGNER' in workflow
     and 'grep -F "Signer #1 certificate SHA-256 digest: $EXPECTED_SIGNER"' in workflow
     and 'MEELANO_SIGNING_CERT_SHA256' in build,
     'CI باید گواهی خروجی جدید را با fingerprint چرخش‌یافته تطبیق دهد و همان را در APK پین کند')
need('1a2ed0dd70759d6e10c77a4641eeeb8f15972b76d99af351470216955b46d616' in workflow
     and '1a2ed0dd70759d6e10c77a4641eeeb8f15972b76d99af351470216955b46d616' in build,
     'CI و Gradle باید گواهیِ افشاشده را برای انتشار جدید رد کنند')
need('MeelanoLocalOwnership.namespace' in main and 'profile.user' in main
     and 'sql-user=' in main and 'private String ownerScopedPreferenceKey(String key, String ownerKey)' in main,
     'namespace دادهٔ محلی باید حساب و هویت endpoint/کاربر SQL را جدا کند')
network_start = main.find('    private void runNetworkJob(String title, NetworkJob job, NetworkCallback callback) {')
network_end = main.find('\n    private String prefString(', network_start) if network_start >= 0 else -1
network_body = main[network_start:network_end] if network_start >= 0 and network_end > network_start else ''
need('requestOwner' in network_body and network_body.count('requestOwner.equals(localDataOwnerNamespace())') >= 3,
     'callbackهای شبکه باید هویت مالک زمان درخواست را پیش و پس از اجرا اعتبارسنجی کنند')
need('private String taxPrefString(String key, String def, String ownerKey)' in main
     and 'ownerScopedPreferenceKey(key, ownerKey)' in main
     and not re.search(r'\b(?:prefString|prefSecret|prefSetCopy|savePrefSet)\(KEY_TAX_[A-Z_]+', main),
     'تنظیمات، tokenها و وضعیت مودیان باید فقط با namespace حساب خوانده/نوشته شوند')
tax_send_start = main.find('    private String sendTaxRows(JSONArray rows, String ownerKey, String endpoint, String memoryId,')
tax_send_end = main.find('\n    private JSONObject buildTaxPayload(', tax_send_start) if tax_send_start >= 0 else -1
tax_send_body = main[tax_send_start:tax_send_end] if tax_send_start >= 0 and tax_send_end > tax_send_start else ''
need('private volatile UserSession session;' in main
     and tax_send_body.count('MeelanoLocalOwnership.matchesOwner(ownerKey, localDataOwnerNamespace())') >= 3
     and 'ownerChanged' in tax_send_body
     and 'saveTaxPrefSet(KEY_TAX_SENT, sent, ownerKey)' in tax_send_body
     and (ROOT / 'app/src/test/java/ir/meelano/android/MeelanoLocalOwnershipTest.java').exists(),
     'ارسال گروهی مودیان باید تغییر مالک را پیش/پس از درخواست متوقف و نتیجه را برای مالک اولیه نگه دارد')
http_start = main.find('    private String httpRequest(String target, String method, String body, String bearer,')
http_end = main.find('\n    private String readStreamText(', http_start) if http_start >= 0 else -1
http_body = main[http_start:http_end] if http_start >= 0 and http_end > http_start else ''
need('"https".equalsIgnoreCase(url.getProtocol())' in http_body
     and 'setInstanceFollowRedirects(false)' in http_body
     and 'url.getUserInfo() != null' in http_body,
     'ارسال دادهٔ مالیاتی باید TLS معتبر داشته باشد و redirect/اطلاعات محرمانه در URL را رد کند')
need('MEELANO-v7.0.11-release.apk' in workflow and 'signerSha256' in workflow and 'latest-unified.json' in workflow,
     'CI فایل APK و فیدِ دارای digest و گواهی امضای آن را منتشر نمی‌کند')

# The uploaded project archive is the authority for the user's original installation key.
archive = ROOT / 'Test.zip'
need(archive.exists(), 'بستهٔ منبع کاربر (Test.zip) موجود نیست')
if archive.exists():
    try:
        with zipfile.ZipFile(archive) as z:
            names = set(z.namelist())
        need('Test/signing/meelano-install.p12' in names,
             'کلید نصب در مسیر مورد انتظار داخل Test.zip پیدا نشد')
        need('Test/src/main/res/drawable-nodpi/ic_launcher_art.png' in names,
             'منابع آیکون اصلی در بستهٔ کاربر موجود نیست')
    except Exception as e:
        errors.append('Test.zip خوانده نشد: %s' % e)

if errors:
    for item in errors:
        print('🔴 ' + item)
    print('unified app check: %d ایراد' % len(errors))
    sys.exit(1)
print('unified app check: 0 ایراد — شناسه/آیکون/مجوزها/امضای نسخهٔ یکپارچه محافظت می‌شوند')
