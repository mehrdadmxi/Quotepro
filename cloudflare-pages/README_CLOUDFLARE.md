# راهنمای کامل راه‌اندازی QuotePro روی Cloudflare Pages

پوشه `cloudflare-pages` به صورت کامل، مستقل و بدون نیاز به مرحله Build (با فونت فارسی داخلی، نسخه کامل وب اپلیکیشن و فایل نصبی اندروید `quotepro.apk`) آماده استقرار روی **Cloudflare Pages** است.

## روش ۱: استقرار فوری بدون نیاز به کدنویسی (Direct Upload)
1. وارد پنل Cloudflare شوید و به بخش **Workers & Pages** بروید.
2. روی **Create** و سپس تب **Pages** و گزینه **Direct Upload** کلیک کنید.
3. یک نام پروژه انتخاب کنید (مثلاً `quotepro`) و پوشه **`cloudflare-pages`** را به صورت کامل آپلود (Drag & Drop) کنید.
4. روی **Deploy site** کلیک کنید؛ سایت شما بلافاصله روی آدرس `https://quotepro.pages.dev` بدون نیاز به VPN و بدون خطای ۴۰۳ در دسترس خواهد بود.

## روش ۲: اتصال از طریق GitHub
1. پروژه را در مخزن GitHub خود Push کنید.
2. در Cloudflare Pages گزینه **Connect to Git** را انتخاب کنید.
3. تنظیمات ساخت (Build settings) را دقیقاً به این صورت وارد کنید:
   - **Production branch:** `main`
   - **Root directory (یا Path):** `cloudflare-pages`
   - **Framework preset:** `None`
   - **Build command:** (خالی بگذارید)
   - **Build output directory:** (خالی بگذارید یا `.` وارد کنید تا پوشه `functions/` هم همراه سایت دیپلوی شود)
4. روی **Save and Deploy** بزنید.

## روش ۳: استقرار با Wrangler CLI
در ترمینال داخل پوشه `cloudflare-pages` دستور زیر را اجرا کنید:
```bash
npx wrangler pages deploy . --project-name=quotepro
```

## امکانات آماده در نسخه Cloudflare Pages
- نسخه کامل وب‌اپلیکیشن QuotePro با تقویم شمسی، مدیریت مشتریان، کالاها و خدمات، صدور پیش‌فاکتور و فاکتور، ثبت امضا، بارگذاری لوگو و مهر PNG، قالب‌های متنوع، چاپ/خروجی PDF فارسی مرورگر و سهمیه روزانه.
- دستیار هوش مصنوعی (تکمیل هوشمند پیش‌فاکتور و نگارش پیام مشتری) از طریق Cloudflare Pages Function (`/api/ai-quote`).
- لینک مستقیم دانلود و نصب نسخه بومی اندروید از مسیر `/quotepro.apk`.

## فعال‌سازی دستیار هوش مصنوعی روی Cloudflare Pages
برای اینکه قابلیت هوش مصنوعی در نسخه وب کار کند و کلید شما در کد کلاینت افشا نشود:
1. در پنل Cloudflare Pages وارد پروژه شوید و به بخش **Settings → Environment variables** بروید.
2. یک متغیر از نوع **Secret** (Encrypted) با نام دقیق زیر اضافه کنید:
   - نام متغیر: `XINGCHI_GPT_API_KEY`
   - مقدار: کلید API سرویس `api.xingchiapi.com`
3. یک بار پروژه را مجدداً Deploy کنید تا `/functions/api/ai-quote.js` به متغیر محیطی دسترسی داشته باشد.

## فعال‌سازی ورود مشترک بین وب‌سایت و اپلیکیشن اندروید (QUOTEPRO_KV)
برای اینکه کاربری که در وب‌سایت ثبت‌نام می‌کند بتواند بلافاصله با همان شماره تماس یا ایمیل و رمز عبور در اپلیکیشن اندروید هم وارد شود (و برعکس):
1. در پنل Cloudflare از منوی **Storage & Databases → KV** یک Namespace جدید بسازید (مثلاً با نام `quotepro-accounts`).
2. وارد پروژه Pages خود (**quotepro**) شوید و به بخش **Settings → Bindings (یا Functions → KV namespace bindings)** بروید.
3. یک Binding از نوع **KV namespace** برای **Production** (و Preview) اضافه کنید:
   - **Variable name:** `QUOTEPRO_KV`
   - **KV namespace:** `quotepro-accounts`
4. یک بار پروژه را مجدداً Deploy کنید؛ از این پس تمام حساب‌ها و پروفایل‌ها به‌صورت امن بین وب‌سایت و اپلیکیشن اندروید مشترک و همگام خواهند بود.

## فعال‌سازی درگاه پرداخت اشتراک BluPay ($0.67 ماهانه / $5 سالانه - USDT TRC20)
- اشتراک ماهانه (۰.۶۷ دلار): `https://blupay.me/buttons/oEFHmnUm6S`
- اشتراک سالانه (۵ دلار): `https://blupay.me/buttons/oQminhM2CO`

برای فعال‌سازی تایید خودکار پرداخت‌ها از طریق وب‌هوک BluPay:
1. در پنل Cloudflare Pages وارد پروژه شوید و به بخش **Settings → Variables and secrets** بروید.
2. یک متغیر از نوع **Secret** (Encrypted) با نام دقیق **`BLUPAY_WEBHOOK_SECRET`** اضافه کنید و مقدار **Webhook signing secret** دریافتی از BluPay را در آن قرار دهید.
3. *(اختیاری)* برای جایگزینی لینک دکمه‌ها از متغیرهای `BLUPAY_MONTHLY_BUTTON_URL` و `BLUPAY_YEARLY_BUTTON_URL` استفاده کنید.
4. در پنل **BluPay** برای POS/فروشگاه خود (`d026a061-2936-4e72-95ae-8dd43acc4711`) آدرس Webhook را دقیقاً روی نشانی زیر تنظیم کنید:
   - `https://quotepro.ir/api/blupay-webhook`


