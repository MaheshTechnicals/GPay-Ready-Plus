(() => {
  const REPO = "MaheshTechnicals/GPay-Ready-Plus";
  const API = `https://api.github.com/repos/${REPO}/releases/latest`;
  const CACHE_KEY = "gpr-latest-v1", TTL = 30 * 60 * 1000;
  const $ = (s) => document.querySelector(s);
  document.documentElement.classList.add("js");

  // scroll reveal
  const io = "IntersectionObserver" in window
    ? new IntersectionObserver((es) => es.forEach((e) => { if (e.isIntersecting) { e.target.classList.add("in"); io.unobserve(e.target); } }), { rootMargin: "0px 0px -8% 0px" })
    : null;
  document.querySelectorAll(".reveal").forEach((el) => io ? io.observe(el) : el.classList.add("in"));

  // copy command
  document.querySelectorAll("[data-copy]").forEach((b) => b.addEventListener("click", async () => {
    const t = document.getElementById(b.dataset.copy).textContent;
    try { await navigator.clipboard.writeText(t); b.textContent = "Copied"; } catch { b.textContent = "Select"; }
    setTimeout(() => (b.textContent = "Copy"), 1600);
  }));

  const mb = (n) => (n / 1048576).toFixed(1) + " MB";
  const ABI_INFO = {
    "arm64-v8a": "Most phones since 2017",
    "armeabi-v7a": "Older 32-bit phones",
    "x86_64": "Emulators and Chromebooks",
    "x86": "Old emulators",
    "universal": "Works everywhere, larger"
  };

  async function detectAbi() {
    // Only guess on Android; a desktop visitor is not installing on this machine.
    const d = navigator.userAgentData;
    const isAndroid = (d && d.mobile) || /Android/i.test(navigator.userAgent);
    if (!isAndroid) return null;
    try {
      if (d && d.getHighEntropyValues) {
        const v = await d.getHighEntropyValues(["architecture", "bitness"]);
        if (v.architecture === "arm") return v.bitness === "32" ? "armeabi-v7a" : "arm64-v8a";
        if (v.architecture === "x86") return v.bitness === "32" ? "x86" : "x86_64";
      }
    } catch {}
    return "arm64-v8a";
  }

  async function load() {
    try {
      const c = JSON.parse(localStorage.getItem(CACHE_KEY) || "null");
      if (c && Date.now() - c.t < TTL) return c.d;
    } catch {}
    const r = await fetch(API, { headers: { Accept: "application/vnd.github+json" } });
    if (!r.ok) throw new Error(r.status);
    const d = await r.json();
    try { localStorage.setItem(CACHE_KEY, JSON.stringify({ t: Date.now(), d })); } catch {}
    return d;
  }

  function render(rel, abi) {
    const apks = rel.assets.filter((a) => /\.apk$/i.test(a.name)).map((a) => {
      const m = a.name.match(/-(arm64-v8a|armeabi-v7a|x86_64|x86|universal)\.apk$/i);
      return { abi: m ? m[1].toLowerCase() : "universal", url: a.browser_download_url, size: a.size, name: a.name };
    });
    if (!apks.length) throw new Error("no apk");
    const order = ["arm64-v8a", "armeabi-v7a", "x86_64", "x86", "universal"];
    apks.sort((a, b) => order.indexOf(a.abi) - order.indexOf(b.abi));
    const pick = apks.find((a) => a.abi === abi) || apks.find((a) => a.abi === "universal") || apks[0];
    const ver = rel.tag_name || rel.name;

    document.querySelectorAll("[data-dl-link]").forEach((a) => { a.href = pick.url; });
    const main = $("#hero-dl .btn-main"); if (main) main.textContent = "Download APK";
    const meta = $("[data-dl-meta]"); if (meta) meta.textContent = `${ver} · ${pick.abi} · ${mb(pick.size)}`;

    $("#get-sub").textContent = abi
      ? "Detected your phone. The recommended file is highlighted."
      : "Pick the file for your phone. If unsure, take universal.";
    $("#rel-ver").textContent = ver;
    $("#rel-date").textContent = "Released " + new Date(rel.published_at).toLocaleDateString("en-IN", { day: "numeric", month: "long", year: "numeric" });
    const main2 = $("#rel-main"); main2.href = pick.url; main2.textContent = `Download ${pick.abi}`;
    $("#abis").innerHTML = apks.map((a) => `
      <li class="${a === pick ? "rec" : ""}">
        <span class="name">${a.abi}<span class="hint">${ABI_INFO[a.abi] || ""}</span></span>
        <span class="size">${mb(a.size)}</span>
        <a class="get-apk" href="${a.url}" rel="noopener" aria-label="Download ${a.abi} APK">APK</a>
      </li>`).join("");
    const sums = rel.assets.find((a) => /SHA256/i.test(a.name));
    const s = $("#rel-sums"); if (sums) s.href = sums.browser_download_url; else s.hidden = true;
    $("#rel-notes").href = rel.html_url;
    $("#rel").hidden = false;
  }

  function fallback(msg) {
    $("#get-sub").textContent = msg;
    const link = `https://github.com/${REPO}/releases`;
    $("#get-sub").insertAdjacentHTML("beforeend", ` <a class="link" href="${link}" rel="noopener">Open the releases page</a>`);
  }

  (async () => {
    try { render(await load(), await detectAbi()); }
    catch (e) {
      fallback(String(e.message) === "404" ? "The first release is on its way." : "Could not reach GitHub just now.");
    }
  })();
})();
