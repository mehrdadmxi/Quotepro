/**
 * Cloudflare Pages Function: /api/ai-quote
 * پراکسی امن سرور-ساید برای اتصال به API هوش مصنوعی https://api.xingchiapi.com
 * کلید XINGCHI_GPT_API_KEY فقط از Environment Variables کلودفلر خوانده می‌شود.
 */

const BASE_URL = "https://api.xingchiapi.com";
const DEFAULT_RESPONSES_MODEL = "gpt-6-astra";
const LEGACY_CHAT_MODEL = "gpt-4o-mini";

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
  let trimmed = String(text || "").trim();
  if (trimmed.startsWith("```")) {
    trimmed = trimmed
      .replace(/^```(?:json)?\s*/i, "")
      .replace(/\s*```$/i, "")
      .trim();
  }
  const start = trimmed.indexOf("{");
  const end = trimmed.lastIndexOf("}");
  if (start >= 0 && end > start) {
    return trimmed.slice(start, end + 1);
  }
  return trimmed;
}

function extractResponseText(root) {
  if (!root || typeof root !== "object") return "";
  if (typeof root.output_text === "string" && root.output_text.trim()) {
    return root.output_text.trim();
  }
  if (Array.isArray(root.output)) {
    const parts = [];
    for (const item of root.output) {
      const contentArr = Array.isArray(item?.content) ? item.content : [];
      for (const part of contentArr) {
        const txt = String(part?.text || part?.output_text || "").trim();
        if (txt) parts.push(txt);
      }
    }
    if (parts.length > 0) return parts.join("\n").trim();
  }
  const choice = root?.choices?.[0]?.message?.content;
  return typeof choice === "string" ? choice.trim() : "";
}

function formatUpstreamError(status, rawText) {
  let errObj = null;
  try {
    errObj = JSON.parse(rawText)?.error || null;
  } catch (_) {}
  const msg = String(errObj?.message || "").trim();
  const code = String(errObj?.code || "").trim();

  if (/insufficient|balance|quota/i.test(msg)) {
    return `موجودی یا اعتبار کلید API سرویس هوش مصنوعی کافی نیست (کد ${status}).`;
  }
  if (code === "client_not_allowed") {
    return `سرویس‌دهنده هوش مصنوعی دسترسی این کلاینت را محدود کرده است (کد ${status}).`;
  }
  if (msg) {
    return `خطای سرویس هوش مصنوعی (کد ${status}): ${msg.slice(0, 140)}`;
  }
  return `خطای سرویس هوش مصنوعی (کد ${status}).`;
}

async function callXingchiAi({ apiKey, model, systemPrompt, userPrompt }) {
  const responsesRes = await fetch(`${BASE_URL}/v1/responses`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Authorization": `Bearer ${apiKey}`
    },
    body: JSON.stringify({
      model: model || DEFAULT_RESPONSES_MODEL,
      instructions: systemPrompt,
      input: userPrompt
    })
  });

  const responsesRaw = await responsesRes.text();
  if (responsesRes.ok) {
    const parsed = JSON.parse(responsesRaw);
    const content = extractResponseText(parsed);
    if (!content) {
      return { ok: false, status: 502, error: "پاسخ معتبری از سرویس دریافت نشد." };
    }
    return { ok: true, content };
  }

  if (responsesRes.status !== 404 && responsesRes.status !== 405) {
    return {
      ok: false,
      status: responsesRes.status >= 400 && responsesRes.status < 500 ? responsesRes.status : 502,
      error: formatUpstreamError(responsesRes.status, responsesRaw)
    };
  }

  const chatRes = await fetch(`${BASE_URL}/v1/chat/completions`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Authorization": `Bearer ${apiKey}`
    },
    body: JSON.stringify({
      model: LEGACY_CHAT_MODEL,
      temperature: 0.4,
      messages: [
        { role: "system", content: systemPrompt },
        { role: "user", content: userPrompt }
      ]
    })
  });

  const chatRaw = await chatRes.text();
  if (!chatRes.ok) {
    return {
      ok: false,
      status: chatRes.status >= 400 && chatRes.status < 500 ? chatRes.status : 502,
      error: formatUpstreamError(chatRes.status, chatRaw)
    };
  }

  const chatParsed = JSON.parse(chatRaw);
  const chatContent = extractResponseText(chatParsed);
  if (!chatContent) {
    return { ok: false, status: 502, error: "پاسخ معتبری از سرویس دریافت نشد." };
  }
  return { ok: true, content: chatContent };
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
    const configuredModel = String(context.env?.XINGCHI_MODEL || DEFAULT_RESPONSES_MODEL).trim();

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

      const aiResult = await callXingchiAi({
        apiKey,
        model: configuredModel,
        systemPrompt,
        userPrompt: `فروشگاه: ${storeName}\nسفارش مشتری: ${prompt}`
      });

      if (!aiResult.ok) {
        return jsonResponse({ error: aiResult.error }, aiResult.status);
      }

      const parsed = JSON.parse(stripJsonFence(aiResult.content));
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
      if (documentSummary.length < 3 || documentSummary.length > 3000) {
        return jsonResponse({ error: "خلاصه سند نامعتبر است." }, 400);
      }

      const systemPrompt =
        "شما دستیار فروش حرفه‌ای برای کسب‌وکارهای ایرانی هستید. یک پیام کوتاه، مودبانه، آماده کپی برای واتساپ یا تلگرام به فارسی بنویسید تا فروشنده همراه سند برای مشتری ارسال کند. حداکثر ۸ خط باشد.";

      const aiResult = await callXingchiAi({
        apiKey,
        model: configuredModel,
        systemPrompt,
        userPrompt: `بر اساس اطلاعات زیر پیام ارسال سند را بنویس:\n${documentSummary}`
      });

      if (!aiResult.ok) {
        return jsonResponse({ error: aiResult.error }, aiResult.status);
      }

      const message = String(aiResult.content || "").trim();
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
