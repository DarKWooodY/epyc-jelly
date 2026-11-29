// EPYC Jelly — site. Inlined into the pages by build.mjs. No library, no tracker.
(() => {
	const root = document.documentElement;
	const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
	const $$ = (s, el = document) => [...el.querySelectorAll(s)];

	// Reveal sections as they come into view
	const io = new IntersectionObserver((entries) => {
		for (const e of entries) if (e.isIntersecting) { e.target.classList.add("in"); io.unobserve(e.target); }
	}, { rootMargin: "0px 0px -12% 0px" });
	$$(".reveal").forEach((el) => io.observe(el));

	// Everything tied to the scroll runs in one frame callback
	const tv = document.querySelector(".tv");
	const story = document.querySelector(".screens");
	const devices = story?.querySelector(".devices");
	const steps = story ? $$(".step", story) : [];
	const dots = story ? $$(".dots i", story) : [];
	const words = $$(".statement .w");
	const statement = document.querySelector(".statement");
	const count = document.querySelector(".screens .count b");
	let ticking = false;

	function frame() {
		ticking = false;
		const vh = innerHeight;
		const max = root.scrollHeight - vh;
		root.style.setProperty("--scroll", max > 0 ? (scrollY / max).toFixed(4) : 0);

		if (tv && !calm) {
			const r = tv.getBoundingClientRect();
			const p = Math.min(1, Math.max(0, (vh - r.top) / (vh * 0.9)));
			tv.style.setProperty("--p", p.toFixed(3));
		}

		if (story && devices && innerWidth > 860) {
			const r = story.getBoundingClientRect();
			const p = Math.min(0.999, Math.max(0, -r.top / (r.height - vh)));
			const step = Math.floor(p * steps.length);
			if (devices.dataset.step !== String(step)) {
				devices.dataset.step = step;
				steps.forEach((s, i) => s.classList.toggle("on", i === step));
				dots.forEach((d, i) => d.classList.toggle("on", i === step));
					if (count) count.textContent = "0" + (step + 1);
			}
		}

		if (statement && words.length) {
			const r = statement.getBoundingClientRect();
			const p = Math.min(1, Math.max(0, (vh * 0.85 - r.top) / (r.height * 0.9)));
			const lit = Math.round(p * words.length);
			words.forEach((w, i) => w.classList.toggle("lit", i < lit));
		}
	}
	const onScroll = () => { if (!ticking) { ticking = true; requestAnimationFrame(frame); } };
	addEventListener("scroll", onScroll, { passive: true });
	addEventListener("resize", onScroll);
	frame();

	// Close look at the player: pills switch the picture, and cycle on their own until touched
	const pills = $$(".pill");
	const shots = $$(".media img");
	let auto;
	function select(i) {
		pills.forEach((p, n) => p.setAttribute("aria-selected", n === i));
		shots.forEach((s, n) => s.classList.toggle("on", n === i));
	}
	pills.forEach((p, i) => p.addEventListener("click", () => { clearInterval(auto); select(i); }));
	if (pills.length && !calm) {
		const media = document.querySelector(".media");
		let current = 0;
		const start = () => { auto = setInterval(() => select(current = (current + 1) % pills.length), 4200); };
		new IntersectionObserver(([e]) => { clearInterval(auto); if (e.isIntersecting) start(); }).observe(media);
		pills.forEach((p, i) => p.addEventListener("click", () => { current = i; }));
	}

	// Count up the numbers when they show
	const counter = new IntersectionObserver((entries) => {
		for (const e of entries) {
			if (!e.isIntersecting) continue;
			counter.unobserve(e.target);
			const el = e.target, end = +el.dataset.count;
			if (calm || !end) continue;
			const t0 = performance.now();
			const tick = (t) => {
				const k = Math.min(1, (t - t0) / 1400);
				el.textContent = Math.round(end * (1 - Math.pow(1 - k, 3))) + (el.dataset.suffix || "");
				if (k < 1) requestAnimationFrame(tick);
			};
			requestAnimationFrame(tick);
		}
	});
	$$("[data-count]").forEach((el) => counter.observe(el));

	// Pointer effects: a light that follows the cursor on tiles, buttons pulled toward it
	if (!calm && matchMedia("(hover: hover)").matches) {
		$$(".tile").forEach((t) => t.addEventListener("pointermove", (e) => {
			const r = t.getBoundingClientRect();
			t.style.setProperty("--x", e.clientX - r.left + "px");
			t.style.setProperty("--y", e.clientY - r.top + "px");
		}));
		$$(".btn-jelly").forEach((b) => {
			b.addEventListener("pointermove", (e) => {
				const r = b.getBoundingClientRect();
				b.style.setProperty("--mx", (e.clientX - r.left - r.width / 2) * 0.18 + "px");
				b.style.setProperty("--my", (e.clientY - r.top - r.height / 2) * 0.3 + "px");
			});
			b.addEventListener("pointerleave", () => { b.style.setProperty("--mx", "0px"); b.style.setProperty("--my", "0px"); });
		});
	}

	// Offer the other language once, without moving anyone by force
	const hint = document.querySelector(".hint");
	if (hint && !localStorage.getItem("lang-hint")) {
		const want = (navigator.language || "").slice(0, 2);
		if (want && want === hint.dataset.lang) setTimeout(() => hint.classList.add("show"), 1800);
		hint.querySelector("button").addEventListener("click", () => { hint.classList.remove("show"); localStorage.setItem("lang-hint", "1"); });
	}
})();
