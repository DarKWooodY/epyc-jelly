// Shared by every page of the site (inlined by build.mjs).

// Language menu: a language picked by hand is kept, so the automatic choice never overrides it
document.querySelectorAll(".langs a[data-lang]").forEach((a) => a.addEventListener("click", () => {
	try { localStorage.setItem("lang", a.dataset.lang); } catch (e) {}
}));
document.addEventListener("click", (e) => {
	document.querySelectorAll(".langs[open]").forEach((d) => { if (!d.contains(e.target)) d.removeAttribute("open"); });
});
document.addEventListener("keydown", (e) => {
	if (e.key === "Escape") document.querySelectorAll(".langs[open]").forEach((d) => d.removeAttribute("open"));
});

// Audience measurement: present only when a Google Analytics id is set in build.mjs, and loaded
// only after the visitor agrees. The answer is kept six months, then asked again (CNIL).
(function () {
	const banner = document.querySelector(".consent");
	if (!banner) return;
	const id = banner.dataset.ga;
	const KEY = "consent";
	const SIX_MONTHS = 182 * 24 * 3600 * 1000;
	function read() {
		try {
			const v = JSON.parse(localStorage.getItem(KEY));
			if (v && Date.now() - v.t < SIX_MONTHS) return v.ok;
		} catch (e) {}
		return null;
	}
	function load() {
		if (window.gtag) return;
		window.dataLayer = window.dataLayer || [];
		window.gtag = function () { window.dataLayer.push(arguments); };
		window.gtag("js", new Date());
		window.gtag("config", id);
		const s = document.createElement("script");
		s.async = true;
		s.src = "https://www.googletagmanager.com/gtag/js?id=" + id;
		document.head.appendChild(s);
	}
	function clearCookies() {
		const domain = location.hostname.replace(/^www\./, "");
		document.cookie.split(";").forEach((c) => {
			const name = c.split("=")[0].trim();
			if (/^_ga/.test(name)) {
				document.cookie = name + "=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/; domain=." + domain;
				document.cookie = name + "=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/";
			}
		});
	}
	function save(ok) {
		try { localStorage.setItem(KEY, JSON.stringify({ ok, t: Date.now() })); } catch (e) {}
		banner.hidden = true;
		if (ok) load();
		else { clearCookies(); if (window.gtag) location.reload(); }
	}
	banner.querySelector("[data-ok]").addEventListener("click", () => save(true));
	banner.querySelector("[data-no]").addEventListener("click", () => save(false));
	document.querySelectorAll("[data-cookies]").forEach((a) => a.addEventListener("click", (e) => { e.preventDefault(); banner.hidden = false; }));
	const answer = read();
	if (answer === true) load();
	else if (answer === null) banner.hidden = false;
})();
