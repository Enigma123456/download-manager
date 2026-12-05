// Download Manager: розширення для Chrome, Edge і Opera (на рушії Chromium).
// Перехоплює завантаження браузера й передає посилання програмі Download Manager.
// Якщо програма не запущена, завантаження виконує сам браузер, як зазвичай.

const api = typeof browser !== "undefined" ? browser : chrome;
const ENDPOINT = "http://127.0.0.1:48151";

async function sendToManager(url) {
  try {
    const response = await fetch(ENDPOINT + "/add", {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Download-Manager": "1" },
      body: JSON.stringify({ url })
    });
    return response.ok;
  } catch (e) {
    return false;
  }
}

api.downloads.onCreated.addListener(async (item) => {
  const url = item.finalUrl || item.url;
  if (!/^https?:\/\//i.test(url)) {
    return;
  }
  if (await sendToManager(url)) {
    try {
      await api.downloads.cancel(item.id);
      await api.downloads.erase({ id: item.id });
    } catch (e) {
    }
  }
});

// Пункт контекстного меню для посилань: «Завантажити через Download Manager»
api.runtime.onInstalled.addListener(() => {
  api.contextMenus.create({
    id: "dm-download-link",
    title: "Завантажити через Download Manager",
    contexts: ["link"]
  });
});

api.contextMenus.onClicked.addListener((info) => {
  if (info.menuItemId === "dm-download-link" && info.linkUrl) {
    sendToManager(info.linkUrl);
  }
});
