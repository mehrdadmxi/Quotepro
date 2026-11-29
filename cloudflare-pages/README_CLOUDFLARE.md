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
   - **Framework preset:** `None`
   - **Build command:** (خالی بگذارید)
   - **Build output directory:** `cloudflare-pages`
4. روی **Save and Deploy** بزنید.

## روش ۳: استقرار با Wrangler CLI
در ترمینال داخل پوشه `cloudflare-pages` دستور زیر را اجرا کنید:
```bash
npx wrangler pages deploy . --project-name=quotepro
```

## امکانات آماده در نسخه Cloudflare Pages
- نسخه کامل وب‌اپلیکیشن QuotePro با تقویم شمسی، مدیریت مشتریان، کالاها و خدمات، صدور پیش‌فاکتور و فاکتور، ثبت امضا، بارگذاری لوگو و مهر PNG، قالب‌های متنوع، چاپ/خروجی PDF فارسی مرورگر و سهمیه روزانه.
- لینک مستقیم دانلود و نصب نسخه بومی اندروید از مسیر `/quotepro.apk`.
