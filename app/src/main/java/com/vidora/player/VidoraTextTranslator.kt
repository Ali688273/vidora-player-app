package com.vidora.player

import android.content.Context

object VidoraTextTranslator {

    fun translate(
        context: Context,
        text: String
    ): String {

        if (
            VidoraLanguageManager.isPersian(
                context
            )
        ) {
            return text
        }

        return translations[text] ?: text
    }

    fun t(
        context: Context,
        text: String
    ): String {

        return translate(
            context,
            text
        )
    }

    private val translations =
        mapOf(

            "تنظیمات Vidora Player" to
                "Vidora Player Settings",

            "تنظیمات" to
                "Settings",

            "ظاهر" to
                "Appearance",

            "حالت تاریک" to
                "Dark mode",

            "نمایش ویدئوهای مخفی" to
                "Show hidden videos",

            "پخش" to
                "Playback",

            "ادامه پخش از آخرین موقعیت" to
                "Resume from last position",

            "پخش خودکار ویدئوی بعدی" to
                "Autoplay next video",

            "پخش در پس‌زمینه" to
                "Background playback",

            "روشن ماندن صفحه هنگام پخش" to
                "Keep screen on during playback",

            "کنترل‌های حرکتی" to
                "Gesture controls",

            "سرعت پیش‌فرض" to
                "Default speed",

            "سرعت" to
                "Speed",

            "نسبت تصویر" to
                "Aspect ratio",

            "تطبیق" to
                "Fit",

            "کامل" to
                "Fill",

            "زیرنویس" to
                "Subtitle",

            "اندازه زیرنویس" to
                "Subtitle size",

            "نادیده گرفتن اندازه داخلی زیرنویس" to
                "Ignore embedded subtitle size",

            "پس‌زمینه زیرنویس" to
                "Subtitle background",

            "زیرنویس ضخیم" to
                "Bold subtitles",

            "تأخیر زیرنویس برای ویدئوی فعلی" to
                "Subtitle delay for current video",

            "برای تغییر تأخیر، از کنترل زیرنویس داخل پخش‌کننده استفاده کنید." to
                "To change the delay, use the subtitle controls inside the player.",

            "زبان برنامه" to
                "App language",

            "زبان" to
                "Language",

            "خودکار — زبان گوشی" to
                "Automatic — Device language",

            "فارسی" to
                "Persian",

            "English" to
                "English",

            "لغو" to
                "Cancel",

            "باشه" to
                "OK",

            "امکانات" to
                "Features",

            "🌐 پخش ویدئوی آنلاین" to
                "🌐 Online video",

            "🔒 پوشه خصوصی" to
                "🔒 Private vault",

            "📂 انتخاب پوشه رسانه" to
                "📂 Select media folder",

            "📋 مدیریت پلی‌لیست‌ها" to
                "📋 Manage playlists",

            "⚙️ تنظیمات دسترسی سیستم" to
                "⚙️ System accessibility settings",

            "🔄 بازگردانی تنظیمات" to
                "🔄 Reset settings",

            "پلی‌لیست‌ها" to
                "Playlists",

            "هنوز پلی‌لیستی ساخته نشده است." to
                "No playlists have been created yet.",

            "بازگردانی تنظیمات" to
                "Reset settings",

            "بازگشت" to
                "Back",

            "تمام صفحه" to
                "Fullscreen",

            "ویدئوی قبلی" to
                "Previous video",

            "ویدئوی بعدی" to
                "Next video",

            "توقف" to
                "Pause",

            "توقف یا پخش" to
                "Play / Pause",

            "صدا" to
                "Audio",

            "اشتراک" to
                "Share",

            "اشتراک‌گذاری" to
                "Share",

            "حذف" to
                "Delete",

            "بیشتر" to
                "More",

            "قفل" to
                "Lock",

            "قفل صفحه" to
                "Lock screen",

            "علاقه‌مندی‌ها" to
                "Favorites",

            "افزودن به علاقه‌مندی‌ها" to
                "Add to favorites",

            "حذف از علاقه‌مندی‌ها" to
                "Remove from favorites",

            "افزودن به پلی‌لیست" to
                "Add to playlist",

            "پلی‌لیست" to
                "Playlist",

            "پلی‌لیست جدید" to
                "New playlist",

            "مدیریت پلی‌لیست‌ها" to
                "Manage playlists",

            "تغییر نام" to
                "Rename",

            "تغییر نام ویدئو" to
                "Rename video",

            "ذخیره" to
                "Save",

            "بستن" to
                "Close",

            "ساختن" to
                "Create",

            "مرتب‌سازی" to
                "Sort",

            "جدیدترین" to
                "Newest",

            "نام" to
                "Name",

            "حجم" to
                "Size",

            "همه پوشه‌ها" to
                "All folders",

            "پوشه" to
                "Folder",

            "ویدئو ندارد" to
                "No videos",

            "هیچ ویدئویی پیدا نشد." to
                "No videos found.",

            "نتیجه‌ای برای جستجو پیدا نشد." to
                "No search results.",

            "این پوشه ویدئویی ندارد." to
                "This folder has no videos.",

            "حذف ویدئو" to
                "Delete video",

            "آیا از حذف این ویدئو مطمئن هستید؟" to
                "Are you sure you want to delete this video?",

            "مخفی کردن" to
                "Hide",

            "نمایش فهرستی" to
                "List view",

            "نمایش شبکه‌ای" to
                "Grid view",

            "تنظیمات پخش" to
                "Playback settings",

            "همگام‌سازی صدا" to
                "Audio sync",

            "همگام‌سازی زیرنویس" to
                "Subtitle sync",

            "کیفیت ویدئو" to
                "Video quality",

            "صف پخش" to
                "Playback queue",

            "افزودن به صف" to
                "Add to queue",

            "نمایش صف" to
                "Show queue",

            "پاک کردن صف" to
                "Clear queue",

            "خواب" to
                "Sleep timer",

            "زمان‌سنج خواب" to
                "Sleep timer",

            "پخش ویدئو" to
                "Play video",

            "سایر" to
                "Other",

            "مجوز دسترسی به ویدئوها داده نشد." to
                "Video access permission was not granted.",

            "تغییر نام انجام نشد." to
                "Rename failed.",

            "حذف ویدئو انجام نشد." to
                "Video deletion failed.",

            "مدیریت پلی‌لیست در دسترس نیست." to
                "Playlist management is unavailable.",

            "پخش" to
                "Play",

            "خودکار" to
                "Automatic",

            "خودکار • فارسی" to
                "Automatic • Persian",

            "Automatic • English" to
                "Automatic • English",

            "ارتفاع کامل" to
                "Full height",

            "افقی" to
                "Landscape",

            "اندازه انتخابی تو اعمال شود" to
                "Use your chosen size",

            "این پلی‌لیست حذف شود؟" to
                "Delete this playlist?",

            "با دکمه خانه صدا ادامه پیدا کند" to
                "Audio keeps playing with Home button",

            "باز نشد" to
                "Could not open",

            "بازکردن قفل فقط با نگه‌داشتن" to
                "Unlock only by long-press",

            "بازگردانی همه تنظیمات" to
                "Reset all settings",

            "برش" to
                "Crop",

            "بساز" to
                "Create",

            "بعد از پایان، ویدئوی بعدی شروع شود" to
                "Next video starts after this one ends",

            "بله" to
                "Yes",

            "تأخیر کلی زیرنویس" to
                "Global subtitle delay",

            "تکرار" to
                "Repeat",

            "جای عمودی زیرنویس" to
                "Subtitle vertical position",

            "جهت صفحه" to
                "Screen orientation",

            "خاموش" to
                "Off",

            "دسترسی پوشه را به برنامه بده" to
                "Grant the app folder access",

            "رنگ زیرنویس" to
                "Subtitle color",

            "روشن/تاریک در همه صفحه‌ها اعمال می‌شود" to
                "Light/dark applies on every screen",

            "زرد" to
                "Yellow",

            "ساختن و حذف پلی‌لیست" to
                "Create and delete playlists",

            "ساخته شد" to
                "Created",

            "سبز" to
                "Green",

            "سفید" to
                "White",

            "سفید، زرد، سبز یا فیروزه‌ای" to
                "White, yellow, green or cyan",

            "صفحه وسط فیلم خاموش نشود" to
                "Screen stays on during the movie",

            "عرض کامل" to
                "Full width",

            "عمودی" to
                "Portrait",

            "فیروزه‌ای" to
                "Cyan",

            "قفل کودک" to
                "Child lock",

            "لینک مستقیم ویدئو را پخش کن" to
                "Play a direct video link",

            "متن روی پس‌زمینه تیره خواناتر شود" to
                "Text is more readable on a dark background",

            "متن زیرنویس پررنگ شود" to
                "Subtitle text becomes bold",

            "مجوزها و اطلاعات برنامه" to
                "App permissions and info",

            "نام تکراری یا خالی است" to
                "Name is empty or already used",

            "نام پلی‌لیست" to
                "Playlist name",

            "همه" to
                "All",

            "همه تنظیمات ویدورا به حالت اول برگردد؟" to
                "Reset all Vidora settings to defaults?",

            "همه گزینه‌ها به حالت اول برگردند" to
                "All options return to defaults",

            "همه گزینه‌ها واقعی و ذخیره می‌شوند" to
                "Every option is real and saved",

            "همین ویدئو" to
                "This video",

            "ویدئو" to
                "Video",

            "ویدئو از همان دقیقه ادامه پیدا کند" to
                "Video resumes from where you left off",

            "ویدئوهای خصوصی با رمز" to
                "Private videos with a password",

            "ویدئوی بعدی شانسی انتخاب شود" to
                "Next video is chosen randomly",

            "پخش تصادفی" to
                "Shuffle",

            "پخش پس‌زمینه صدا" to
                "Background audio playback",

            "پوشه انتخاب شده است" to
                "Folder is selected",

            "پوشه رسانه ذخیره شد" to
                "Media folder saved",

            "پوشه‌ها و فایل‌های مخفی در فهرست دیده شوند" to
                "Hidden folders and files appear in the list",

            "کشش" to
                "Stretch",

            "کشیدن برای صدا، نور و جلو/عقب" to
                "Swipe for volume, brightness and seek",

            "گام جلو/عقب با دو لمس" to
                "Double-tap seek step",

            "۱۰ ثانیه" to
                "10 seconds",

            "۱۵ ثانیه" to
                "15 seconds",

            "۳۰ ثانیه" to
                "30 seconds",

            "۵ ثانیه" to
                "5 seconds",

            "▶ پخش" to
                "▶ Playback",

            "⚙ تنظیمات ویدورا" to
                "⚙ Vidora Settings",

            "⚙️ تنظیمات برنامه در سیستم" to
                "⚙️ App settings in system",

            "➕ پلی‌لیست جدید" to
                "➕ New playlist",

            "🌐 زبان برنامه" to
                "🌐 App language",

            "🎨 رنگ زیرنویس" to
                "🎨 Subtitle color",

            "🎨 ظاهر و زبان" to
                "🎨 Appearance & language",

            "💬 زیرنویس" to
                "💬 Subtitle",

            "🔄 بازگردانی همه تنظیمات" to
                "🔄 Reset all settings",

            "🧰 امکانات" to
                "🧰 Features",

            "این نام قبلاً استفاده شده است." to
                "This name is already used.",

            "این پلی‌لیست خالی است." to
                "This playlist is empty.",

            "تغییر نام پلی‌لیست" to
                "Rename playlist",

            "حذف از پلی‌لیست" to
                "Remove from playlist",

            "حذف پلی‌لیست" to
                "Delete playlist",

            "نام پلی‌لیست را وارد کنید." to
                "Enter a playlist name.",

            "نمایش ویدئوها" to
                "Show videos",

            "پخش ویدئوها" to
                "Play videos",

            "بنر ۳۰ دقیقه حذف شد 🎁" to
                "Banner removed for 30 minutes 🎁",

            "جستجوی ویدئو" to
                "Search videos",

            "در حال بارگذاری ویدئوها..." to
                "Loading videos...",

            "هنوز ویدئوی علاقه‌مندی نداری." to
                "No favorite videos yet.",

            "هنوز ویدئویی برای ادامه تماشا نیست." to
                "Nothing to continue watching yet.",

            "۱ ویدئو" to
                "1 video",

            "⭐ علاقه‌مندی‌ها" to
                "⭐ Favorites",

            "🎞 همه ویدئوها" to
                "🎞 All videos",

            "🕘 ادامه تماشا" to
                "🕘 Continue watching"
        )
}
