/**
 * Cloudflare Pages Function: /api/ai-quote
 * پراکسی امن سرور-ساید برای اتصال به API هوش مصنوعی https://api.xingchiapi.com
 * کلید XINGCHI_GPT_API_KEY فقط از Environment Variables کلودفلر خوانده می‌شود.
 */

const ENDPOINT = "https://api.xingchiapi.com/v1/chat/completions";
const MODEL = "gpt-4o-mini";

function jsonResponse(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store"
    }
  });
}

function stripJsonFence(text) {
  const trimmed = String(text || "").trim();
  if (trimmed.startsWith("```")) {
    return trimmed
      .replace(/^```(?:json)?\s*/i, "")
      .replace(/\s*```$/i, "")
      .trim();
  }
  return trimmed;
}

export async function onRequestPost(context) {
  try {
    const apiKey = String(context.env?.XINGCHI_GPT_API_KEY || "").trim();
    if (!apiKey || apiKey === "MY_XINGCHI_GPT_API_KEY") {
      return jsonResponse(
        {
          error:
            "کلید XINGCHI_GPT_API_KEY در تنظیمات Environment Variables کلودفلر تعریف نشده است."
        },
        503
      );
    }

    const body = await context.request.json().catch(() => null);
    if (!body || typeof body !== "object") {
      return jsonResponse({ error: "درخواست نامعتبر است." }, 400);
    }

    const mode = String(body.mode || "");

    if (mode === "quote") {
      const prompt = String(body.prompt || "").trim();
      const storeName = String(body.storeName || "فروشگاه").trim().slice(0, 120);
      if (prompt.length < 3 || prompt.length > 1000) {
        return jsonResponse(
          { error: "لطفاً شرح سفارش را بین ۳ تا ۱۰۰۰ کاراکتر بنویسید." },
          400
        );
      }

      const systemPrompt = [
        "شما دستیار حرفه‌ای صدور پیش‌فاکتور در نرم‌افزار QuotePro برای کسب‌وکارهای ایرانی هستید.",
        "فقط و فقط یک JSON معتبر برگردانید (بدون markdown یا توضیح اضافه) با ساختار دقیق زیر:",
        '{"items":[{"title":"نام کالا یا خدمت به فارسی","unit":"عدد|دستگاه|پروژه|ماه|متر|ساعت","quantity":1,"unitPrice":1000000}],"notes":"توضیحات کوتاه شرایط پرداخت و تحویل به فارسی"}',
        "همه قیمت‌ها به تومان باشند و حداکثر ۶ ردیف کاربردی پیشنهاد دهید."
      ].join("\n");

      const upstream = await fetch(ENDPOINT, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Authorization": `Bearer ${apiKey}`
        },
        body: JSON.stringify({
          model: MODEL,
          temperature: 0.4,
          messages: [
            { role: "system", content: systemPrompt },
            { role: "user", content: `فروشگاه: ${storeName}\nسفارش مشتری: ${prompt}` }
          ]
        })
      });

      const rawText = await upstream.text();
      if (!upstream.ok) {
        return jsonResponse(
          { error: `خطای سرویس هوش مصنوعی (کد ${upstream.status}).` },
          502
        );
      }

      const completion = JSON.parse(rawText);
      const content = completion?.choices?.[0]?.message?.content;
      if (!content) {
        return jsonResponse({ error: "پاسخ معتبری از سرویس دریافت نشد." }, 502);
      }

      const parsed = JSON.parse(stripJsonFence(content));
      const rawItems = Array.isArray(parsed?.items) ? parsed.items.slice(0, 10) : [];
      const items = rawItems
        .map((it) => ({
          title: String(it?.title || "").trim().slice(0, 140),
          unit: String(it?.unit || "عدد").trim().slice(0, 24) || "عدد",
          quantity: Math.max(0.5, Number(it?.quantity) || 1),
          unitPrice: Math.max(0, Math.round(Number(it?.unitPrice) || 0))
        }))
        .filter((it) => it.title.length > 0);

      const notes = String(parsed?.notes || "").trim().slice(0, 600);
      return jsonResponse({ items, notes });
    }

    if (mode === "message") {
      const documentSummary = String(body.documentSummary || "").trim();
      if (documentSummary.length < 10 || documentSummary.length > 3000) {
        return jsonResponse({ error: "خلاصه سند نامعتبر است." }, 400);
      }

      const systemPrompt =
        "شما دستیار فروش حرفه‌ای برای کسب‌وکارهای ایرانی هستید. یک پیام کوتاه، مودبانه، آماده کپی برای واتساپ یا تلگرام به فارسی بنویسید تا فروشنده همراه سند برای مشتری ارسال کند. حداکثر ۸ خط باشد.";

      const upstream = await fetch(ENDPOINT, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Authorization": `Bearer ${apiKey}`
        },
        body: JSON.stringify({
          model: MODEL,
          temperature: 0.5,
          messages: [
            { role: "system", content: systemPrompt },
            { role: "user", content: documentSummary }
          ]
        })
      });

      const rawText = await upstream.text();
      if (!upstream.ok) {
        return jsonResponse(
          { error: `خطای سرویس هوش مصنوعی (کد ${upstream.status}).` },
          502
        );
      }

      const completion = JSON.parse(rawText);
      const message = String(completion?.choices?.[0]?.message?.content || "").trim();
      if (!message) {
        return jsonResponse({ error: "متن پیام تولید نشد." }, 502);
      }

      return jsonResponse({ message });
    }

    return jsonResponse({ error: "نوع عملیات پشتیبانی نمی‌شود." }, 400);
  } catch (_) {
    return jsonResponse({ error: "خطا در پردازش درخواست هوش مصنوعی." }, 500);
  }
}
