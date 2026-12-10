// Builds the site into ../www: one page per language, CSS and JS inlined so a page is a single request.
// Usage: node site/src/build.mjs   — then upload the content of site/www to the web host.
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const out = join(here, "..", "www");
const SITE = "https://epycjelly.com";
const APK = "https://github.com/dodoepycapps/epyc-jelly/releases/latest";
const GITHUB = "https://github.com/dodoepycapps/epyc-jelly";
const KOFI = "https://ko-fi.com/dodoepycapps";
// The privacy policy lives on the site, one page per language (the address given to Google Play)
const PRIVACY_EN = "/privacy/";
const PRIVACY_FR = "/fr/confidentialite/";
const LEGAL_EN = "/legal/";
const LEGAL_FR = "/fr/mentions-legales/";

// Google Analytics 4 measurement id ("G-XXXXXXXXXX"). Empty: no measurement, no banner, no cookie.
// Once set, the script loads only after the visitor accepts in the consent banner.
const GA_ID = "G-13LV8JXPYW";

// Publisher of the site, shown in the legal notice (LCEN, art. 6). Fill in before publishing.
const PUBLISHER = {
	name: "Thomas Carlier", // first and last name, or the company name
	status: "",    // e.g. "Entrepreneur individuel — SIRET 123 456 789 00012" (leave empty for a private person)
	address: "Rive-de-Gier (42), France", // postal address
	email: "dodoepycapps@gmail.com", // contact address
	director: "Thomas Carlier", // publication director
};
// Host of the site (o2switch.fr, homepage and terms of sale, checked 29 Nov 2026)
const HOST = "o2switch, SAS au capital de 100 000 €, RCS Clermont-Ferrand, SIRET 510 909 807 00032 — Chemin des Pardiaux, 63000 Clermont-Ferrand, France — 04 44 44 60 40 — www.o2switch.fr";
const missing = Object.entries(PUBLISHER).filter(([k, v]) => !v && k !== "status").map(([k]) => k);
if (missing.length) console.warn("⚠ Legal notice incomplete, fill PUBLISHER in build.mjs:", missing.join(", "));

const common = readFileSync(join(here, "common.js"), "utf8")
	.split("\n").map((l) => l.trim()).filter((l) => l && !l.startsWith("//")).join("\n");

const globe = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c2.5 2.7 3.8 5.7 3.8 9s-1.3 6.3-3.8 9c-2.5-2.7-3.8-5.7-3.8-9S9.5 5.7 12 3z"/></svg>';
const chev = '<svg class="chev" viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m3 4.5 3 3 3-3"/></svg>';
const LANG_NAMES = { en: ["English", "EN"], fr: ["Français", "FR"] };

/** Language menu of a page whose versions live at urls = { en, fr }. */
function langMenu(lang, urls) {
	const label = lang === "en" ? "Language" : "Langue";
	return `<details class="langs"><summary aria-label="${label}">${globe}${LANG_NAMES[lang][1]}${chev}</summary><ul>${Object.keys(urls).map((l) =>
		`<li><a href="${urls[l]}" hreflang="${l}" lang="${l}" data-lang="${l}"${l === lang ? ' aria-current="page"' : ""}>${LANG_NAMES[l][0]}<small>${LANG_NAMES[l][1]}</small></a></li>`).join("")}</ul></details>`;
}

/**
 * Sends a first-time visitor to the version in the language of their system, before anything is drawn.
 * A language picked in the menu wins over it; search engine robots are never moved.
 */
function autoLang(lang, urls) {
	return `<script>(function(){try{var u=${JSON.stringify(urls)};if(/bot|crawl|spider|slurp|lighthouse|preview/i.test(navigator.userAgent))return;var w=localStorage.getItem("lang");if(!w){var l=navigator.languages||[navigator.language||""];for(var i=0;i<l.length;i++){var c=String(l[i]).slice(0,2).toLowerCase();if(u[c]){w=c;break}}}if(w&&w!=="${lang}"&&u[w])location.replace(u[w]+location.hash)}catch(e){}})()</script>`;
}

/** Consent banner, only when Google Analytics is set up. */
function consent(lang) {
	if (!GA_ID) return "";
	const privacy = lang === "en" ? PRIVACY_EN : PRIVACY_FR;
	return lang === "en"
		? `<div class="consent" data-ga="${GA_ID}" role="dialog" aria-label="Cookies" hidden><p>We would like to measure how many people visit this site with Google Analytics, which sets cookies. Nothing is loaded unless you agree. <a href="${privacy}">Learn more</a></p><div class="row"><button type="button" data-no>Refuse</button><button type="button" data-ok>Accept</button></div></div>`
		: `<div class="consent" data-ga="${GA_ID}" role="dialog" aria-label="Cookies" hidden><p>Nous aimerions mesurer la fréquentation du site avec Google Analytics, qui dépose des cookies. Rien n'est chargé sans ton accord. <a href="${privacy}">En savoir plus</a></p><div class="row"><button type="button" data-no>Refuser</button><button type="button" data-ok>Accepter</button></div></div>`;
}

const css = readFileSync(join(here, "style.css"), "utf8")
	.replace(/\/\*[\s\S]*?\*\//g, "").replace(/\s+/g, " ").replace(/\s*([{};:,>])\s*/g, "$1").replace(/;}/g, "}").trim();
const js = readFileSync(join(here, "main.js"), "utf8")
	.split("\n").map((l) => l.trim()).filter((l) => l && !l.startsWith("//")).join("\n");

const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");

const icon = {
	download: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3v12m0 0-5-5m5 5 5-5M4 19h16"/></svg>',
	shield: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3 4 6v6c0 5 3.5 8 8 9 4.5-1 8-4 8-9V6z"/><path d="m9 12 2 2 4-4"/></svg>',
	code: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m8 6-6 6 6 6M16 6l6 6-6 6"/></svg>',
	heart: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z"/></svg>',
};

const T = {
	en: {
		path: "/",
		title: "EPYC Jelly — The Jellyfin player for Android TV, phone and tablet",
		description: "EPYC Jelly plays your Jellyfin movies, shows, music and live TV on Android TV, Google TV, Fire TV, phones and tablets. Direct play, downloads, watch together. Free, no ads, no trackers.",
		skip: "Skip to content",
		nav: [["#screens", "Screens"], ["#player", "Player"], ["#features", "Features"], ["#privacy", "Privacy"], ["#faq", "FAQ"]],
		otherLang: "Français",
		download: "Download",
		heroLines: ["Your library.", "*Like the movies.*"],
		lede: "A polished player for your own Jellyfin server. Movies, shows, music and live TV, on the TV, the phone and the tablet.",
		getApk: "Download for Android",
		play: "Coming soon to Google Play",
		note: "Free · No ads · No trackers · Open source",
		heroAlt: "EPYC Jelly home screen on a TV, showing Sintel and the Continue watching row",
		formats: ["4K", "HDR10", "Dolby Vision", "Dolby Atmos", "HEVC", "AV1", "5.1", "Direct play", "Subtitles", "Chapters", "Skip intro", "Chromecast", "Quick Connect", "Live TV"],
		screensEyebrow: "Android TV · Google TV · Fire TV · Phone · Tablet",
		steps: [
			["Made for the big screen.", "A home screen that moves with you: the backdrop, a preview or the theme music of the highlighted title, and every row at the press of a remote."],
			["Just as at home on a tablet.", "The same app lays itself out for the couch: larger shelves, touch everywhere, and the same library."],
			["And it fits in your pocket.", "Browse, play, download for the train, cast to the TV. Your server, wherever you are."],
		],
		shotsAlt: ["EPYC Jelly on a TV", "EPYC Jelly library on a tablet", "EPYC Jelly home screen on a phone"],
		playerEyebrow: "The player",
		playerTitle: "A player that hides nothing.",
		playerSub: "EPYC Jelly plays the original file whenever your device can, and tells you in plain words when the server has to convert it.",
		pills: [
			["Direct play first", "Quality, audio track, speed and chapters at hand. When a conversion is needed, the reason is spelled out.", "tv-03-player", "The EPYC Jelly video player with its controls"],
			["Languages at a glance", "4K, HDR, Dolby Vision, Atmos, audio and subtitle languages: shown on the title page, before you press play.", "tv-02-details", "A movie page with its formats and languages"],
			["Pick up where you left off", "Continue watching and Next up open the home screen. The next episode starts on its own, the intro can be skipped.", "tv-01-home", "The Continue watching row on the home screen"],
		],
		metrics: [["0", "ads, trackers or analytics", true], ["4", "languages: English, French, Spanish, German"], ["3", "screen sizes, one single app"], ["100", "% open source", false, "%"]],
		featuresEyebrow: "Everything else",
		featuresTitle: "Everything you expect. And then some.",
		tiles: [
			["t-7", "Offline, for real.", "Download a movie, a season, a whole show or an album, <strong>in original quality or lighter</strong>. What you watch offline is reported to the server once you are back.", "tv-08-downloads", "The downloads screen", ""],
			["t-5", "Music, even screen off.", "Albums, artists, playlists, lyrics and instant mix, playing in the background.", "phone-09-now-playing", "The music player on a phone", "phone"],
			["t-6", "Watch together.", "Synchronised playback across devices, with an invitation. Same scene, same second, even far apart.", "tv-06-watch-together", "The watch together panel", ""],
			["t-6", "Your whole library.", "Movies, shows, collections and home videos, with filters and search that answers as you type.", "tablet-04-library", "The library on a tablet", ""],
		],
		wide: ["Every account, every server.", "Several people or several servers on one device. Sign a TV in from your phone with <strong>Quick Connect</strong>, without typing a password. Cast to a Chromecast in one tap.", "tv-05-album", "An album page on a TV"],
		statement: "No ads. No trackers. No account to create. Just *your* server, *your* movies.",
		privacyEyebrow: "Privacy",
		privacyTitle: "It talks to your server. And that's it.",
		privacySub: "EPYC Jelly needs a Jellyfin server that is already set up. The app brings no content: it plays what is on your server.",
		cards: [
			["shield", "Private by design", `No ads, no trackers, no analytics. Your data stays between the app and your server. <a href="${PRIVACY_EN}">Privacy policy</a>`],
			["code", "Open source", `Every line can be read, checked and improved. <a href="${GITHUB}">Source code on GitHub</a>`],
			["heart", "Free, for good", `No subscription, no paid version. If you like it, you can <a href="${KOFI}">buy us a coffee on Ko-fi</a>.`],
		],
		faqTitle: "Questions? Answers.",
		faq: [
			["What is EPYC Jelly?", "EPYC Jelly is a free client for Jellyfin, the open media server. It plays your movies, shows, music and live TV on Android TV, Google TV, Fire TV, Android phones and tablets."],
			["Do I need a Jellyfin server?", "Yes. EPYC Jelly provides no content: it connects to a Jellyfin server you, a friend or your family already run, at home or online."],
			["Is it really free?", "Yes. No subscription, no ads, no paid tier. Donations on Ko-fi help, but nothing is locked."],
			["Does it work on a Fire TV Stick?", `Yes. Install the APK from the <a href="${APK}">GitHub releases</a> page, for instance with the Downloader app. The app then tells you when a new version is out.`],
			["Can I watch offline?", "Yes. Download movies, episodes, seasons, shows or albums, in original quality or converted lighter by your server, over Wi-Fi only if you wish."],
			["When is it on Google Play?", "EPYC Jelly is in testing on Google Play right now. Until it opens to everyone, the APK on GitHub is the same app."],
		],
		finalTitle: "Your movies deserve better.",
		finalSub: "Install EPYC Jelly, enter the address of your Jellyfin server, and that's it.",
		kofi: "Support us on Ko-fi",
		credits: "Pictures show open movies by Blender Studio (Sintel, Big Buck Bunny, Tears of Steel, Cosmos Laundromat, Spring, Charge, Sprite Fright…), © Blender Foundation, CC BY — studio.blender.org.",
		disclaimer: "EPYC Jelly does not provide, host or link to any content: it only plays the media on the Jellyfin server you connect to. Use it with content you own or have the right to watch. EPYC Jelly is an independent project, not affiliated with the Jellyfin project, which it thanks for its free and open server. Android, Android TV, Google TV, Google Play and Chromecast are trademarks of Google LLC. Fire TV is a trademark of Amazon.",
		footerLinks: [[LEGAL_EN, "Legal notice"], [PRIVACY_EN, "Privacy policy"], [GITHUB, "Source code"], [APK, "Releases"], [KOFI, "Ko-fi"]],
		hint: ["Version française", "Close"],
	},
	fr: {
		path: "/fr/",
		title: "EPYC Jelly — Le lecteur Jellyfin pour Android TV, téléphone et tablette",
		description: "EPYC Jelly lit tes films, séries, musique et TV en direct Jellyfin sur Android TV, Google TV, Fire TV, téléphone et tablette. Lecture directe, téléchargements, visionnage à plusieurs. Gratuit, sans pub ni traqueur.",
		skip: "Aller au contenu",
		nav: [["#screens", "Écrans"], ["#player", "Lecteur"], ["#features", "Fonctions"], ["#privacy", "Vie privée"], ["#faq", "FAQ"]],
		otherLang: "English",
		download: "Télécharger",
		heroLines: ["Ta médiathèque.", "*Comme au cinéma.*"],
		lede: "Un lecteur soigné pour ton propre serveur Jellyfin. Films, séries, musique et TV en direct, sur la TV, le téléphone et la tablette.",
		getApk: "Télécharger pour Android",
		play: "Bientôt sur Google Play",
		note: "Gratuit · Sans pub · Sans traqueur · Open source",
		heroAlt: "L'accueil d'EPYC Jelly sur une TV, avec Sintel et la rangée Continuer à regarder",
		formats: ["4K", "HDR10", "Dolby Vision", "Dolby Atmos", "HEVC", "AV1", "5.1", "Lecture directe", "Sous-titres", "Chapitres", "Passer l'intro", "Chromecast", "Quick Connect", "TV en direct"],
		screensEyebrow: "Android TV · Google TV · Fire TV · Téléphone · Tablette",
		steps: [
			["Pensé pour le grand écran.", "Un accueil vivant : le fond, l'extrait ou la musique du titre survolé, et chaque rangée à portée de télécommande."],
			["Aussi à l'aise sur tablette.", "La même application se met en page pour le canapé : de grandes rangées, du tactile partout, la même médiathèque."],
			["Et elle tient dans ta poche.", "Parcours, lance, télécharge pour le train, diffuse sur la TV. Ton serveur, où que tu sois."],
		],
		shotsAlt: ["EPYC Jelly sur une TV", "La médiathèque d'EPYC Jelly sur une tablette", "L'accueil d'EPYC Jelly sur un téléphone"],
		playerEyebrow: "Le lecteur",
		playerTitle: "Un lecteur qui ne te cache rien.",
		playerSub: "EPYC Jelly lit le fichier d'origine dès que ton appareil le peut, et te dit en clair quand le serveur doit le convertir.",
		pills: [
			["La lecture directe d'abord", "Qualité, piste audio, vitesse et chapitres sous la main. Quand une conversion est nécessaire, la raison est écrite en clair.", "tv-03-player", "Le lecteur vidéo d'EPYC Jelly et ses commandes"],
			["Les langues d'un coup d'œil", "4K, HDR, Dolby Vision, Atmos, langues audio et sous-titres : affichés sur la fiche, avant même de lancer.", "tv-02-details", "La fiche d'un film avec ses formats et ses langues"],
			["Reprends où tu t'es arrêté", "« Continuer à regarder » et « À suivre » ouvrent l'accueil. L'épisode suivant démarre tout seul, l'intro se passe.", "tv-01-home", "La rangée Continuer à regarder sur l'accueil"],
		],
		metrics: [["0", "pub, traqueur ou statistique", true], ["4", "langues : français, anglais, espagnol, allemand"], ["3", "tailles d'écran, une seule app"], ["100", "% open source", false, "%"]],
		featuresEyebrow: "Et tout le reste",
		featuresTitle: "Tout ce que tu attends. Et plus encore.",
		tiles: [
			["t-7", "Hors ligne, pour de vrai.", "Télécharge un film, une saison, une série entière ou un album, <strong>en qualité d'origine ou allégée</strong>. Ce que tu regardes hors ligne est signalé au serveur à ton retour.", "tv-08-downloads", "L'écran des téléchargements", ""],
			["t-5", "La musique, même écran éteint.", "Albums, artistes, playlists, paroles et mix instantané, en arrière-plan.", "phone-09-now-playing", "Le lecteur de musique sur un téléphone", "phone"],
			["t-6", "Regarder ensemble.", "Lecture synchronisée entre plusieurs appareils, avec invitation. Même scène, même seconde, même à distance.", "tv-06-watch-together", "Le panneau Regarder ensemble", ""],
			["t-6", "Toute ta médiathèque.", "Films, séries, collections et vidéos perso, avec des filtres et une recherche qui répond pendant que tu tapes.", "tablet-04-library", "La médiathèque sur une tablette", ""],
		],
		wide: ["Chaque compte, chaque serveur.", "Plusieurs personnes ou plusieurs serveurs sur le même appareil. Connecte une TV depuis ton téléphone avec <strong>Quick Connect</strong>, sans taper de mot de passe. Diffuse sur un Chromecast en un geste.", "tv-05-album", "La page d'un album sur une TV"],
		statement: "Pas de pub. Pas de traqueur. Pas de compte à créer. Juste *ton* serveur, *tes* films.",
		privacyEyebrow: "Vie privée",
		privacyTitle: "Elle parle à ton serveur. Et c'est tout.",
		privacySub: "EPYC Jelly a besoin d'un serveur Jellyfin déjà installé. L'application n'apporte aucun contenu : elle lit ce qui se trouve sur ton serveur.",
		cards: [
			["shield", "Privée par nature", `Aucune pub, aucun traqueur, aucune statistique. Tes données restent entre l'app et ton serveur. <a href="${PRIVACY_FR}">Politique de confidentialité</a>`],
			["code", "Open source", `Chaque ligne peut être lue, vérifiée et améliorée. <a href="${GITHUB}">Code source sur GitHub</a>`],
			["heart", "Gratuite, pour de bon", `Pas d'abonnement, pas de version payante. Si elle te plaît, tu peux <a href="${KOFI}">nous offrir un café sur Ko-fi</a>.`],
		],
		faqTitle: "Des questions ? Des réponses.",
		faq: [
			["Qu'est-ce qu'EPYC Jelly ?", "EPYC Jelly est un client gratuit pour Jellyfin, le serveur multimédia libre. Il lit tes films, séries, musique et TV en direct sur Android TV, Google TV, Fire TV, téléphones et tablettes Android."],
			["Faut-il un serveur Jellyfin ?", "Oui. EPYC Jelly ne fournit aucun contenu : il se connecte à un serveur Jellyfin que toi, un ami ou ta famille faites déjà tourner, à la maison ou en ligne."],
			["C'est vraiment gratuit ?", "Oui. Pas d'abonnement, pas de pub, pas de version payante. Les dons sur Ko-fi aident, mais rien n'est bloqué."],
			["Ça marche sur un Fire TV Stick ?", `Oui. Installe l'APK depuis la page des <a href="${APK}">versions sur GitHub</a>, par exemple avec l'application Downloader. L'app te prévient ensuite à chaque nouvelle version.`],
			["Peut-on regarder hors ligne ?", "Oui. Télécharge films, épisodes, saisons, séries ou albums, en qualité d'origine ou allégée par ton serveur, en Wi-Fi uniquement si tu veux."],
			["Quand arrive-t-elle sur Google Play ?", "EPYC Jelly est en test sur Google Play en ce moment. En attendant son ouverture à tous, l'APK sur GitHub est la même application."],
		],
		finalTitle: "Tes films méritent mieux.",
		finalSub: "Installe EPYC Jelly, entre l'adresse de ton serveur Jellyfin, et c'est tout.",
		kofi: "Nous soutenir sur Ko-fi",
		credits: "Les images montrent des films libres du Blender Studio (Sintel, Big Buck Bunny, Tears of Steel, Cosmos Laundromat, Spring, Charge, Sprite Fright…), © Blender Foundation, CC BY — studio.blender.org.",
		disclaimer: "EPYC Jelly ne fournit, n'héberge et ne référence aucun contenu : l'application lit uniquement les médias du serveur Jellyfin auquel tu te connectes. Utilise-la avec des contenus qui t'appartiennent ou que tu as le droit de regarder. EPYC Jelly est un projet indépendant, sans lien avec le projet Jellyfin, qu'il remercie pour son serveur libre et ouvert. Android, Android TV, Google TV, Google Play et Chromecast sont des marques de Google LLC. Fire TV est une marque d'Amazon.",
		footerLinks: [[LEGAL_FR, "Mentions légales"], [PRIVACY_FR, "Confidentialité"], [GITHUB, "Code source"], [APK, "Versions"], [KOFI, "Ko-fi"]],
		hint: ["English version", "Fermer"],
	},
};


function page(lang) {
	const t = T[lang];
	const other = lang === "en" ? "fr" : "en";
	const o = T[other];
	const img = (name) => `/assets/img/${lang}/${name}.webp`;
	const url = SITE + t.path;

	const ld = [
		{
			"@context": "https://schema.org",
			"@type": "SoftwareApplication",
			name: "EPYC Jelly",
			description: t.description,
			url,
			applicationCategory: "MultimediaApplication",
			operatingSystem: "Android, Android TV, Google TV, Fire OS",
			inLanguage: ["en", "fr", "es", "de"],
			offers: { "@type": "Offer", price: "0", priceCurrency: "EUR" },
			downloadUrl: APK,
			screenshot: SITE + img("tv-01-home"),
			image: `${SITE}/assets/img/logo.webp`,
			sameAs: [GITHUB],
		},
		{
			"@context": "https://schema.org",
			"@type": "FAQPage",
			mainEntity: t.faq.map(([q, a]) => ({ "@type": "Question", name: q, acceptedAnswer: { "@type": "Answer", text: a.replace(/<[^>]+>/g, "") } })),
		},
	];

	const words = t.statement.split(" ").map((w) => {
		const sig = /^\*.*\*[.,]?$/.test(w);
		return `<span class="w${sig ? " sig" : ""}">${esc(w.replace(/\*/g, ""))}</span>`;
	}).join(" ");

	const hero = t.heroLines.map((l, i) => {
		const glow = /^\*.*\*$/.test(l);
		const text = esc(l.replace(/\*/g, ""));
		return `<span class="line"><span${glow ? ' class="glow"' : ""} style="--i:${i}">${text}</span></span>`;
	}).join("");

	return `<!doctype html>
<html lang="${lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
${autoLang(lang, { en: T.en.path, fr: T.fr.path })}
<title>${esc(t.title)}</title>
<meta name="description" content="${esc(t.description)}">
<link rel="canonical" href="${url}">
<link rel="alternate" hreflang="${lang}" href="${url}">
<link rel="alternate" hreflang="${other}" href="${SITE + o.path}">
<link rel="alternate" hreflang="x-default" href="${SITE}/">
<meta name="theme-color" content="#000000">
<meta name="color-scheme" content="dark">
<link rel="icon" type="image/png" href="/favicon.png">
<link rel="apple-touch-icon" href="/apple-touch-icon.png">
<meta property="og:type" content="website">
<meta property="og:site_name" content="EPYC Jelly">
<meta property="og:title" content="${esc(t.title)}">
<meta property="og:description" content="${esc(t.description)}">
<meta property="og:url" content="${url}">
<meta property="og:image" content="${SITE}/assets/img/og-${lang}.jpg">
<meta property="og:image:width" content="1024">
<meta property="og:image:height" content="500">
<meta property="og:locale" content="${lang === "en" ? "en_US" : "fr_FR"}">
<meta name="twitter:card" content="summary_large_image">
<link rel="preload" as="image" href="${img("tv-01-home")}" fetchpriority="high">
<style>${css}</style>
<script type="application/ld+json">${JSON.stringify(ld)}</script>
</head>
<body>
<a class="skip" href="#main">${esc(t.skip)}</a>
<div class="progress" aria-hidden="true"></div>
<header class="nav">
<div class="wrap">
<a class="brand" href="${t.path}" aria-label="EPYC Jelly"><img src="/assets/img/logo.webp" width="28" height="28" alt=""><span>EPYC <b>Jelly</b></span></a>
<ul>${t.nav.map(([h, l]) => `<li><a href="${h}">${esc(l)}</a></li>`).join("")}</ul>
${langMenu(lang, { en: T.en.path, fr: T.fr.path })}
<a class="btn btn-jelly btn-sm" href="${APK}">${esc(t.download)}</a>
</div>
</header>
<main id="main">
<section class="hero">
<div class="wrap">
<div class="lockup"><img src="/assets/img/logo.webp" width="44" height="44" alt="">EPYC Jelly</div>
<h1>${hero}</h1>
<p class="lede">${esc(t.lede)}</p>
<div class="cta">
<a class="btn btn-jelly" href="${APK}">${icon.download}${esc(t.getApk)}</a>
<span class="badge">${esc(t.play)}</span>
</div>
<p class="note">${esc(t.note)}</p>
</div>
<div class="stage"><div class="tv"><img src="${img("tv-01-home")}" srcset="${img("tv-01-home-800")} 800w, ${img("tv-01-home")} 1600w" sizes="(max-width: 1200px) 92vw, 1100px" width="1600" height="900" alt="${esc(t.heroAlt)}" fetchpriority="high"></div></div>
<div class="halo" aria-hidden="true"></div>
</section>

<div class="marquee" aria-hidden="true"><div class="track">${[...t.formats, ...t.formats].map((f, i) => `<span${i % 4 === 0 ? ' class="hot"' : ""}>${esc(f)}</span>`).join("")}</div></div>

<section class="screens" id="screens">
<div class="pin">
<div>
<p class="eyebrow reveal">${esc(t.screensEyebrow)}</p>
<p class="count" aria-hidden="true"><b>01</b> / 0${t.steps.length}</p>
<div class="steps">${t.steps.map(([h, p], i) => `<div class="step${i === 0 ? " on" : ""}"><h2 class="h2" style="font-size:clamp(32px,4vw,56px)">${esc(h)}</h2><p>${esc(p)}</p></div>`).join("")}</div>
<div class="dots" aria-hidden="true">${t.steps.map((_, i) => `<i${i === 0 ? ' class="on"' : ""}></i>`).join("")}</div>
</div>
<div class="devices" data-step="0">
<div class="device d-tv"><img src="${img("tv-02-details")}" srcset="${img("tv-02-details-800")} 800w, ${img("tv-02-details")} 1600w" sizes="(max-width: 860px) 90vw, 66vw" width="1600" height="900" loading="lazy" alt="${esc(t.shotsAlt[0])}"></div>
<div class="device d-tab"><img src="${img("tablet-01-home")}" width="1200" height="900" loading="lazy" alt="${esc(t.shotsAlt[1])}"></div>
<div class="device d-phone"><img src="${img("phone-01-home")}" width="540" height="1170" loading="lazy" alt="${esc(t.shotsAlt[2])}"></div>
</div>
</div>
</section>

<section class="band black" id="player">
<div class="wrap">
<p class="eyebrow reveal">${esc(t.playerEyebrow)}</p>
<h2 class="h2 reveal" style="--d:1">${esc(t.playerTitle)}</h2>
<p class="sub reveal" style="--d:2">${esc(t.playerSub)}</p>
<div class="look reveal" style="--d:3">
<div class="pills" role="tablist">${t.pills.map(([h, p], i) => `<button class="pill" role="tab" aria-selected="${i === 0}"><span class="plus" aria-hidden="true"></span>${esc(h)}</button><p class="pill-text">${esc(p)}</p>`).join("")}</div>
<div class="media">${t.pills.map(([, , s, alt], i) => `<img class="${i === 0 ? "on" : ""}" src="${img(s)}" srcset="${img(s + "-800")} 800w, ${img(s)} 1600w" sizes="(max-width: 860px) 92vw, 760px" width="1600" height="900" loading="lazy" alt="${esc(alt)}">`).join("")}</div>
</div>
<div class="metrics">${t.metrics.map(([n, l, sig, suf], i) => `<div class="metric reveal" style="--d:${i}"><b class="${sig ? "sig" : ""}" data-count="${n}"${suf ? ` data-suffix="${suf}"` : ""}>${n}${suf || ""}</b><span>${esc(suf ? l.replace(/^% /, "") : l)}</span></div>`).join("")}</div>
</div>
</section>

<section class="band" id="features">
<div class="wrap">
<p class="eyebrow reveal">${esc(t.featuresEyebrow)}</p>
<h2 class="h2 reveal" style="--d:1">${esc(t.featuresTitle)}</h2>
<div class="grid">
${t.tiles.map(([span, h, p, s, alt, kind], i) => `<article class="tile ${span} reveal" style="--d:${i % 2}"><div class="copy"><h3>${esc(h)}</h3><p>${p}</p></div><div class="shot ${kind}"><img src="${img(kind ? s : s.startsWith("tv") ? s + "-800" : s)}" ${kind ? 'width="540" height="1170"' : s.startsWith("tablet") ? 'width="1200" height="900"' : 'width="800" height="450"'} loading="lazy" alt="${esc(alt)}"></div></article>`).join("\n")}
<article class="tile t-12 wide reveal"><div class="copy"><h3>${esc(t.wide[0])}</h3><p>${t.wide[1]}</p></div><div class="shot"><img src="${img(t.wide[2])}" srcset="${img(t.wide[2] + "-800")} 800w, ${img(t.wide[2])} 1600w" sizes="(max-width: 860px) 92vw, 700px" width="1600" height="900" loading="lazy" alt="${esc(t.wide[3])}"></div></article>
</div>
</div>
</section>

<section class="statement" aria-label="${esc(t.statement.replace(/\*/g, ""))}"><div class="wrap"><p aria-hidden="true">${words}</p></div></section>

<section class="band light" id="privacy">
<div class="wrap">
<p class="eyebrow reveal">${esc(t.privacyEyebrow)}</p>
<h2 class="h2 reveal" style="--d:1">${esc(t.privacyTitle)}</h2>
<p class="sub reveal" style="--d:2">${esc(t.privacySub)}</p>
<div class="cards">${t.cards.map(([ic, h, p], i) => `<div class="card reveal" style="--d:${i}"><div class="ico">${icon[ic]}</div><h3>${esc(h)}</h3><p>${p}</p></div>`).join("")}</div>
<h2 class="h2 reveal" id="faq" style="margin-top:clamp(90px,12vw,140px)">${esc(t.faqTitle)}</h2>
<div class="faq">${t.faq.map(([q, a], i) => `<details class="reveal" style="--d:${i % 3}"${i === 0 ? " open" : ""}><summary>${esc(q)}</summary><p>${a}</p></details>`).join("")}</div>
</div>
</section>

<section class="final">
<div class="wrap">
<img class="mark reveal" src="/assets/img/logo.webp" width="120" height="120" loading="lazy" alt="">
<h2 class="h2 reveal" style="--d:1">${esc(t.finalTitle)}</h2>
<p class="sub reveal" style="--d:2">${esc(t.finalSub)}</p>
<div class="cta reveal" style="--d:3">
<a class="btn btn-jelly" href="${APK}">${icon.download}${esc(t.getApk)}</a>
<a class="btn btn-ghost" href="${KOFI}">${esc(t.kofi)} <span class="arrow">→</span></a>
</div>
<p class="note reveal" style="--d:4;margin-top:18px"><span class="badge">${esc(t.play)}</span></p>
</div>
</section>
</main>
<footer>
<div class="wrap">
<p>${esc(t.credits)}</p>
<p>${esc(t.disclaimer)}</p>
<nav>${t.footerLinks.map(([h, l]) => `<a href="${h}">${esc(l)}</a>`).join("")}<a href="${o.path}" hreflang="${other}" lang="${other}" data-lang="${other}">${esc(t.otherLang)}</a>${GA_ID ? `<a href="#" data-cookies>Cookies</a>` : ""}<span style="margin-left:auto">© ${new Date().getFullYear()} EPYC Jelly</span></nav>
</div>
</footer>
${consent(lang)}
<script>${js}
${common}</script>
</body>
</html>
`;
}

mkdirSync(join(out, "fr"), { recursive: true });
writeFileSync(join(out, "index.html"), page("en"));
writeFileSync(join(out, "fr", "index.html"), page("fr"));

// ── Privacy policy, from store/confidentialite.md (French first, English after the "---" line) ──
const md = readFileSync(join(here, "..", "..", "store", "confidentialite.md"), "utf8").replace(/\r\n/g, "\n");
const [mdFr, mdEn] = md.split(/\n---\n/);
const inline = (s) => esc(s).replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>").replace(/`(.+?)`/g, "<code>$1</code>");
function mdToHtml(text) {
	const html = [];
	let list = false;
	for (const raw of text.trim().split("\n")) {
		const line = raw.trim();
		if (line.startsWith("- ")) { if (!list) { html.push("<ul>"); list = true; } html.push(`<li>${inline(line.slice(2))}</li>`); continue; }
		if (list) { html.push("</ul>"); list = false; }
		if (!line) continue;
		if (line.startsWith("## ")) html.push(`<h2>${inline(line.slice(3))}</h2>`);
		else if (line.startsWith("# ")) html.push(`<h1>${inline(line.slice(2))}</h1>`);
		else html.push(`<p>${inline(line)}</p>`);
	}
	if (list) html.push("</ul>");
	return html.join("\n");
}
function textPage(lang, urls, title, description, body) {
	const t = T[lang];
	const self = urls[lang];
	return `<!doctype html>
<html lang="${lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
${autoLang(lang, urls)}
<title>${esc(title)} — EPYC Jelly</title>
<meta name="description" content="${esc(description)}">
<link rel="canonical" href="${SITE + self}">
<link rel="alternate" hreflang="en" href="${SITE + urls.en}">
<link rel="alternate" hreflang="fr" href="${SITE + urls.fr}">
<link rel="icon" type="image/png" href="/favicon.png">
<meta name="theme-color" content="#111111">
<style>${css}
.policy{background:var(--text);color:var(--graphite);padding:64px 0 96px}.policy .wrap{max-width:760px}.policy h1{font-size:clamp(32px,5vw,48px);line-height:1.08;margin-bottom:12px}.policy h2{font-size:24px;margin:40px 0 10px}.policy p,.policy li{color:#424245;margin-top:12px}.policy ul{padding-left:20px}.policy strong{color:var(--graphite)}.policy a{color:#0066cc}.policy a:hover{text-decoration:underline}</style>
</head>
<body>
<header class="nav">
<div class="wrap">
<a class="brand" href="${t.path}" aria-label="EPYC Jelly"><img src="/assets/img/logo.webp" width="38" height="38" alt=""><span>EPYC <b>Jelly</b></span></a>
<span style="margin-left:auto"></span>
${langMenu(lang, urls)}
</div>
</header>
<main class="policy"><div class="wrap">
${body}
</div></main>
<footer>
<div class="wrap">
<nav>${t.footerLinks.map(([h, l]) => `<a href="${h}">${esc(l)}</a>`).join("")}${GA_ID ? `<a href="#" data-cookies>Cookies</a>` : ""}<span style="margin-left:auto">© ${new Date().getFullYear()} EPYC Jelly</span></nav>
</div>
</footer>
${consent(lang)}
<script>${common}</script>
</body>
</html>
`;
}
const PRIVACY_URLS = { en: PRIVACY_EN, fr: PRIVACY_FR };
const LEGAL_URLS = { en: LEGAL_EN, fr: LEGAL_FR };
const privacyPage = (lang, body) => textPage(lang, PRIVACY_URLS,
	lang === "en" ? "Privacy policy" : "Politique de confidentialité",
	lang === "en" ? "EPYC Jelly has no ads, no trackers and no analytics: what the app and this site do with your data." : "EPYC Jelly n'a ni pub, ni traqueur, ni statistiques : ce que l'application et ce site font de tes données.",
	mdToHtml(body));

// Legal notice (LCEN, art. 6-III)
const p = (v, fallback) => esc(v || fallback);
const legal = {
	fr: `<h1>Mentions légales</h1>
<h2>Éditeur du site</h2>
<p>${p(PUBLISHER.name, "[nom à compléter]")}${PUBLISHER.status ? "<br>" + esc(PUBLISHER.status) : ""}<br>${p(PUBLISHER.address, "[adresse à compléter]")}<br>Contact : ${PUBLISHER.email ? `<a href="mailto:${esc(PUBLISHER.email)}">${esc(PUBLISHER.email)}</a>` : "[e-mail à compléter]"}</p>
<p>Directeur de la publication : ${p(PUBLISHER.director || PUBLISHER.name, "[à compléter]")}</p>
<h2>Hébergeur</h2>
<p>${esc(HOST)}</p>
<h2>Propriété intellectuelle</h2>
<p>Le code de l'application EPYC Jelly est publié sous licence GPL-3.0 sur <a href="${GITHUB}">GitHub</a>. Les textes, le logo et les visuels du site appartiennent à leur éditeur, sauf mention contraire.</p>
<p>Les images d'exemple montrent des films libres de Blender Studio, © Blender Foundation, sous licence CC BY (studio.blender.org).</p>
<p>EPYC Jelly est un projet indépendant, sans lien avec le projet Jellyfin. Android, Android TV, Google TV, Google Play et Chromecast sont des marques de Google LLC. Fire TV est une marque d'Amazon.</p>
<h2>Contenus</h2>
<p>EPYC Jelly est un lecteur : il ne fournit, n'héberge et ne référence aucun film, série, musique ou chaîne, et n'est lié à aucune source de contenus. Il lit uniquement les médias présents sur le serveur Jellyfin auquel l'utilisateur se connecte. Chaque utilisateur est seul responsable des contenus qu'il y place et lit, et doit s'assurer d'en détenir les droits. L'éditeur ne cautionne aucun usage portant atteinte aux droits d'auteur.</p>
<h2>Données personnelles et cookies</h2>
<p>Le site ne demande aucune donnée personnelle et ne dépose aucun cookie publicitaire. La langue que tu choisis dans le menu est gardée dans ton navigateur (stockage local), uniquement pour t'afficher la bonne version : ce réglage ne quitte pas ton appareil.</p>
${GA_ID ? `<p>Avec ton accord seulement, le site mesure sa fréquentation avec Google Analytics (Google Ireland Ltd), qui dépose des cookies et peut transférer des données vers les États-Unis. Ton choix est gardé six mois ; tu peux le changer à tout moment avec le lien « Cookies » en bas de page.</p>` : `<p>Le site n'utilise aucun outil de mesure d'audience.</p>`}
<p>L'hébergeur conserve des journaux techniques (adresse IP, page demandée, date) pour la sécurité du service. Pour l'application elle-même, voir la <a href="${PRIVACY_FR}">politique de confidentialité</a>. Pour exercer tes droits (accès, rectification, effacement) : l'adresse de contact ci-dessus. Tu peux aussi saisir la CNIL (cnil.fr).</p>
<h2>Liens</h2>
<p>Le site renvoie vers GitHub (téléchargement et code source) et Ko-fi (dons). Ces services ont leurs propres conditions et politiques de confidentialité.</p>`,
	en: `<h1>Legal notice</h1>
<h2>Publisher</h2>
<p>${p(PUBLISHER.name, "[name to fill in]")}${PUBLISHER.status ? "<br>" + esc(PUBLISHER.status) : ""}<br>${p(PUBLISHER.address, "[address to fill in]")}<br>Contact: ${PUBLISHER.email ? `<a href="mailto:${esc(PUBLISHER.email)}">${esc(PUBLISHER.email)}</a>` : "[email to fill in]"}</p>
<p>Publication director: ${p(PUBLISHER.director || PUBLISHER.name, "[to fill in]")}</p>
<h2>Host</h2>
<p>${esc(HOST)}</p>
<h2>Intellectual property</h2>
<p>The code of the EPYC Jelly app is published under the GPL-3.0 licence on <a href="${GITHUB}">GitHub</a>. The texts, logo and pictures of this site belong to its publisher unless stated otherwise.</p>
<p>Example pictures show open movies by Blender Studio, © Blender Foundation, under the CC BY licence (studio.blender.org).</p>
<p>EPYC Jelly is an independent project, not affiliated with the Jellyfin project. Android, Android TV, Google TV, Google Play and Chromecast are trademarks of Google LLC. Fire TV is a trademark of Amazon.</p>
<h2>Content</h2>
<p>EPYC Jelly is a player: it does not provide, host or link to any film, show, music or channel, and is tied to no content source. It only plays the media on the Jellyfin server the user connects to. Each user is solely responsible for the content they put there and play, and must make sure they hold the rights to it. The publisher does not endorse any use that infringes copyright.</p>
<h2>Personal data and cookies</h2>
<p>This site asks for no personal data and sets no advertising cookie. The language you pick in the menu is kept in your browser (local storage), only to show you the right version: it never leaves your device.</p>
${GA_ID ? `<p>Only with your consent, the site measures its audience with Google Analytics (Google Ireland Ltd), which sets cookies and may transfer data to the United States. Your choice is kept six months; change it any time with the "Cookies" link at the bottom of the page.</p>` : `<p>This site uses no audience measurement.</p>`}
<p>The host keeps technical logs (IP address, page requested, date) for the security of the service. For the app itself, see the <a href="${PRIVACY_EN}">privacy policy</a>. To exercise your rights (access, correction, deletion): the contact address above. You may also complain to the CNIL (cnil.fr), the French data protection authority.</p>
<h2>Links</h2>
<p>This site links to GitHub (download and source code) and Ko-fi (donations). These services have their own terms and privacy policies.</p>`,
};
mkdirSync(join(out, "legal"), { recursive: true });
mkdirSync(join(out, "fr", "mentions-legales"), { recursive: true });
writeFileSync(join(out, "legal", "index.html"), textPage("en", LEGAL_URLS, "Legal notice", "Publisher, host, intellectual property, personal data and cookies of epycjelly.com.", legal.en));
writeFileSync(join(out, "fr", "mentions-legales", "index.html"), textPage("fr", LEGAL_URLS, "Mentions légales", "Éditeur, hébergeur, propriété intellectuelle, données personnelles et cookies d'epycjelly.com.", legal.fr));

// Page for the closed test on Google Play: shared by link only, kept out of search engines
const OPT_IN = "https://play.google.com/apps/testing/app.epyc.jelly";
const PLAY = "https://play.google.com/store/apps/details?id=app.epyc.jelly";
const TESTERS_URLS = { en: "/testers/", fr: "/fr/testeurs/" };
const testersCss = `<style>.steps{counter-reset:s;list-style:none;padding:0;margin:28px 0 0}.steps li{counter-increment:s;position:relative;padding:0 0 26px 58px;color:#424245}.steps li::before{content:counter(s);position:absolute;left:0;top:-4px;width:40px;height:40px;border-radius:9999px;display:grid;place-items:center;background:#fbe6ee;color:var(--jelly-2);font:600 18px/1 var(--display)}.steps li strong{display:block;color:var(--graphite);font-size:19px;margin-bottom:4px}.policy .btn{margin-top:12px}.policy .btn-jelly{color:#fff}.policy .btn-jelly:hover{text-decoration:none}.note-box{background:#fff;border-radius:20px;padding:22px 24px;margin-top:28px}</style>`;
const testers = {
	fr: `${testersCss}<h1>Aide-moi à lancer EPYC Jelly 🙏</h1>
<p>Je m'apprête à publier EPYC Jelly, mon lecteur Jellyfin pour Android TV, téléphone et tablette, sur le Google Play Store. Avant d'autoriser la publication, Google demande qu'<strong>au moins 12 personnes testent l'application pendant 14 jours</strong>. C'est là que j'ai besoin de toi : ça prend 2 minutes.</p>
<ol class="steps">
<li><strong>Accepte l'invitation</strong>Ouvre ce lien avec le compte Google (Gmail) que je t'ai demandé, celui de ton téléphone Android, puis appuie sur « Devenir testeur ».<br><a class="btn btn-jelly" href="${OPT_IN}">Devenir testeur</a></li>
<li><strong>Installe l'application</strong>Depuis le Play Store, sur ton téléphone, ta tablette ou ta TV Android (ça peut prendre quelques minutes après l'étape 1).<br><a class="btn btn-jelly" href="${PLAY}">Ouvrir sur le Play Store</a></li>
<li><strong>Garde-la installée 14 jours</strong>Ne la désinstalle pas avant deux semaines, c'est ce que Google vérifie. Ouvre-la de temps en temps si tu peux.</li>
</ol>
<div class="note-box">
<p><strong>Pas de serveur Jellyfin ?</strong> Aucun souci : l'essentiel est d'avoir l'application installée. Si tu en as un, teste tout ce que tu veux !</p>
<p><strong>Un bug, une idée ?</strong> Écris-moi à <a href="mailto:dodoepycapps@gmail.com">dodoepycapps@gmail.com</a>, ou laisse un avis privé aux développeurs depuis la page de l'app sur le Play Store.</p>
<p><strong>Le lien ne marche pas ?</strong> Vérifie que tu es connecté au Play Store avec la même adresse Gmail que celle que tu m'as donnée, ou envoie-moi la bonne adresse.</p>
</div>
<p style="margin-top:28px">Merci mille fois ! — Thomas</p>`,
	en: `${testersCss}<h1>Help me launch EPYC Jelly 🙏</h1>
<p>I'm about to publish EPYC Jelly, my Jellyfin player for Android TV, phone and tablet, on the Google Play Store. Before it allows the launch, Google asks for <strong>at least 12 people to test the app for 14 days</strong>. That's where I need you: it takes 2 minutes.</p>
<ol class="steps">
<li><strong>Accept the invitation</strong>Open this link with the Google account (Gmail) I asked you for, the one on your Android phone, then tap "Become a tester".<br><a class="btn btn-jelly" href="${OPT_IN}">Become a tester</a></li>
<li><strong>Install the app</strong>From the Play Store, on your phone, tablet or Android TV (it can take a few minutes after step 1).<br><a class="btn btn-jelly" href="${PLAY}">Open in the Play Store</a></li>
<li><strong>Keep it installed for 14 days</strong>Don't uninstall it for two weeks: that's what Google checks. Open it now and then if you can.</li>
</ol>
<div class="note-box">
<p><strong>No Jellyfin server?</strong> No problem: what matters is having the app installed. If you have one, test anything you like!</p>
<p><strong>A bug, an idea?</strong> Write to me at <a href="mailto:dodoepycapps@gmail.com">dodoepycapps@gmail.com</a>, or leave private feedback from the app's Play Store page.</p>
<p><strong>The link doesn't work?</strong> Make sure the Play Store is signed in with the same Gmail address you gave me, or send me the right one.</p>
</div>
<p style="margin-top:28px">Thanks a million! — Thomas</p>`,
};
const noindex = (html) => html.replace('<meta charset="utf-8">', '<meta charset="utf-8">\n<meta name="robots" content="noindex">');
mkdirSync(join(out, "testers"), { recursive: true });
mkdirSync(join(out, "fr", "testeurs"), { recursive: true });
writeFileSync(join(out, "testers", "index.html"), noindex(textPage("en", TESTERS_URLS, "Become a tester", "Help launch EPYC Jelly on Google Play: join the test in 2 minutes.", testers.en)));
writeFileSync(join(out, "fr", "testeurs", "index.html"), noindex(textPage("fr", TESTERS_URLS, "Deviens testeur", "Aide à lancer EPYC Jelly sur Google Play : rejoins le test en 2 minutes.", testers.fr)));

mkdirSync(join(out, "privacy"), { recursive: true });
mkdirSync(join(out, "fr", "confidentialite"), { recursive: true });
writeFileSync(join(out, "privacy", "index.html"), privacyPage("en", mdEn));
writeFileSync(join(out, "fr", "confidentialite", "index.html"), privacyPage("fr", mdFr));

const today = new Date().toISOString().slice(0, 10);
writeFileSync(join(out, "sitemap.xml"), `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">
${["en", "fr"].map((l) => `<url><loc>${SITE + T[l].path}</loc><lastmod>${today}</lastmod>
<xhtml:link rel="alternate" hreflang="en" href="${SITE}/"/><xhtml:link rel="alternate" hreflang="fr" href="${SITE}/fr/"/><xhtml:link rel="alternate" hreflang="x-default" href="${SITE}/"/></url>`).join("\n")}
<url><loc>${SITE}/privacy/</loc><lastmod>${today}</lastmod></url>
<url><loc>${SITE}/fr/confidentialite/</loc><lastmod>${today}</lastmod></url>
<url><loc>${SITE}/legal/</loc><lastmod>${today}</lastmod></url>
<url><loc>${SITE}/fr/mentions-legales/</loc><lastmod>${today}</lastmod></url>
</urlset>
`);
// Proof of ownership for Google Search Console (account contact@tom-info.fr): keep it online
writeFileSync(join(out, "google3ccfe4817ef3ff48.html"), "google-site-verification: google3ccfe4817ef3ff48.html");
writeFileSync(join(out, "robots.txt"), `User-agent: *\nAllow: /\nSitemap: ${SITE}/sitemap.xml\n`);
writeFileSync(join(out, ".htaccess"), `# EPYC Jelly — Apache (o2switch)
Options -Indexes
DirectoryIndex index.html
RewriteEngine On
RewriteCond %{HTTPS} off [OR]
RewriteCond %{HTTP_HOST} ^www\\. [NC]
RewriteRule ^ https://epycjelly.com%{REQUEST_URI} [L,R=301]
RewriteRule ^fr$ /fr/ [L,R=301]

<IfModule mod_deflate.c>
AddOutputFilterByType DEFLATE text/html text/css application/javascript image/svg+xml application/xml text/plain
</IfModule>
<IfModule mod_expires.c>
ExpiresActive On
ExpiresByType text/html "access plus 1 hour"
ExpiresByType image/webp "access plus 1 month"
ExpiresByType image/png "access plus 1 month"
ExpiresByType image/jpeg "access plus 1 month"
</IfModule>
<IfModule mod_headers.c>
Header always set X-Content-Type-Options "nosniff"
Header always set Referrer-Policy "strict-origin-when-cross-origin"
Header always set Strict-Transport-Security "max-age=31536000"
Header always set Permissions-Policy "camera=(), microphone=(), geolocation=()"
</IfModule>
AddType image/webp .webp
`);
console.log("built", out);
