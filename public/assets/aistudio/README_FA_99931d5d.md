# بسته محتوایی QuotePro

این بسته شامل ۵ مقاله فارسی، ۵ تصویر اختصاصی، اطلاعات سئو و یک دستور آماده برای Google AI Studio است.

## ساختار پوشه‌ها

- `articles/` پنج مقاله جداگانه با فرمت Markdown
- `images/` تصاویر مقاله‌ها با نام انگلیسی
- `articles.json` محتوای ساختاریافته برای ورود به سیستم مقالات سایت
- `PROMPT_GOOGLE_AI_STUDIO.md` دستور آماده برای پیاده‌سازی مقالات در سایت

## نگاشت تصویر به مقاله

1. `proforma-invoice-vs-invoice.md` ← `05-proforma-invoice-vs-invoice.jpg`
2. `create-online-proforma-invoice.md` ← `06-online-proforma-invoice.jpg`
3. `professional-invoice-design.md` ← `07-professional-invoice-design.jpg`
4. `digital-stamp-and-signature-on-invoice.md` ← `08-digital-stamp-signature.jpg`
5. `sample-proforma-invoice-goods-services.md` ← `09-sample-proforma-goods-services.jpg`

## نکته اجرایی

مسیرهای تصویر در فایل‌های Markdown و JSON به شکل `/images/articles/filename.jpg` نوشته شده‌اند. هنگام پیاده‌سازی، مسیر را با ساختار واقعی پروژه هماهنگ کن. متن مقاله‌ها را بدون تغییر معنایی نمایش بده و قبل از انتشار، لینک ابزار QuotePro را به مسیر واقعی صفحه ساخت پیش‌فاکتور در سایت وصل کن.

## نحوه استفاده

1. فایل ZIP را استخراج کن.
2. پوشه و فایل‌ها را در Google AI Studio به پروژه بده.
3. متن فایل `PROMPT_GOOGLE_AI_STUDIO.md` را به‌عنوان دستور اجرا ارسال کن.
4. از AI Studio بخواه ابتدا ساختار فعلی سایت را بررسی کند و سپس بخش مقالات را با حفظ طراحی و امکانات فعلی اضافه کند.
