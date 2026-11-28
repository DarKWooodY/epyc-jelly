# Fiche Google Play — textes à copier

Limites de Google : nom 30 caractères, description courte 80, description complète 4000.

## Français (langue par défaut)

**Nom de l'application** (10 caractères)

    EPYC Jelly

**Description courte** (75 caractères)

    Un lecteur élégant pour ton serveur Jellyfin, sur TV, téléphone et tablette

**Description complète**

    EPYC Jelly est un lecteur pour ton propre serveur Jellyfin : tes films, tes séries et tes vidéos, dans une interface pensée pour le salon comme pour le téléphone.

    Il te faut un serveur Jellyfin déjà installé et accessible. L'application ne fournit aucun contenu : elle lit ce qui se trouve sur ton serveur.

    UNE INTERFACE QUI DONNE ENVIE
    • Accueil vivant : le fond, l'extrait vidéo ou la musique du titre survolé
    • « Continuer à regarder » et « À suivre » en un coup d'œil
    • Qualité et langues visibles tout de suite : 4K, HDR, Dolby Vision, Atmos
    • Une seule application pour Android TV, Google TV, téléphone et tablette

    UN LECTEUR COMPLET
    • Lecture directe dès que l'appareil le permet, sinon conversion par le serveur, avec l'explication en clair
    • Choix de la qualité, de la piste audio, de la vitesse et des chapitres
    • Sous-titres réglables pendant la lecture : taille, fond, décalage, et recherche en ligne par le serveur
    • Passer l'intro, épisode suivant automatique, heure de fin
    • La TV se cale sur la fréquence d'image du film

    HORS LIGNE
    • Télécharge un film, un épisode, une saison ou une série
    • Qualité d'origine ou version allégée convertie par le serveur
    • Wi-Fi uniquement si tu le souhaites, et gestion de la place utilisée
    • Ce que tu regardes hors ligne est signalé au serveur au retour du réseau

    À PLUSIEURS
    • Regarder ensemble : lecture synchronisée entre plusieurs appareils, avec invitation
    • Plusieurs comptes sur le même appareil
    • Connexion rapide (Quick Connect) : connecte une TV depuis ton téléphone, sans taper de mot de passe
    • Diffusion vers un Chromecast ou une TV compatible Google Cast

    POUR CELLES ET CEUX QUI GÈRENT LE SERVEUR
    • Activité en direct : qui regarde quoi, sur quel appareil, en lecture directe ou convertie

    RESPECT DE LA VIE PRIVÉE
    • Aucune publicité, aucun traqueur, aucune statistique
    • L'application ne parle qu'à ton serveur (et à ta TV quand tu diffuses)
    • Code source ouvert

    EPYC Jelly est un projet indépendant. Il n'est pas affilié au projet Jellyfin, qu'il remercie pour son serveur libre et gratuit.

## Anglais (en-US)

**App name**

    EPYC Jelly

**Short description** (76 characters)

    A polished player for your Jellyfin server, on TV, phone and tablet

**Full description**

    EPYC Jelly is a player for your own Jellyfin server: your movies, shows and videos, in an interface built for the living room as much as for the phone.

    You need a Jellyfin server that is already set up and reachable. The app provides no content: it plays what is on your server.

    AN INTERFACE THAT INVITES YOU IN
    • A living home screen: backdrop, video preview or theme music of the highlighted title
    • "Continue watching" and "Next up" at a glance
    • Quality and languages shown upfront: 4K, HDR, Dolby Vision, Atmos
    • One app for Android TV, Google TV, phones and tablets

    A COMPLETE PLAYER
    • Direct play whenever the device allows it, server conversion otherwise, explained in plain words
    • Pick the quality, the audio track, the speed and the chapter
    • Subtitles adjustable while watching: size, background, timing, and online search through the server
    • Skip intro, automatic next episode, end time
    • The TV matches the frame rate of the film

    OFFLINE
    • Download a movie, an episode, a season or a whole show
    • Original quality or a lighter version converted by the server
    • Wi-Fi only if you wish, with storage management
    • What you watch offline is reported to the server once you are back online

    TOGETHER
    • Watch together: synchronised playback across devices, with invitations
    • Several accounts on the same device
    • Quick Connect: sign a TV in from your phone, without typing a password
    • Cast to a Chromecast or a Google Cast TV

    FOR THOSE WHO RUN THE SERVER
    • Live activity: who is watching what, on which device, direct or converted

    PRIVACY
    • No ads, no trackers, no analytics
    • The app only talks to your server (and to your TV when you cast)
    • Open source

    EPYC Jelly is an independent project. It is not affiliated with the Jellyfin project, which it thanks for its free and open server.

## Autres champs

| Champ | Valeur |
|---|---|
| Catégorie | Lecteurs et éditeurs vidéo |
| Tags | Lecteur multimédia, streaming personnel |
| Adresse e-mail de contact | l'adresse du compte développeur (elle est publique) |
| Site web | l'adresse du dépôt GitHub |
| Politique de confidentialité | l'adresse publique de `store/confidentialite.md` |
| Prix | Gratuit |
| Publicités | Non |
| Achats intégrés | Non |
| Classification du contenu | Répondre « non » à tout : l'appli n'a pas de contenu propre. Elle donne accès à du contenu fourni par l'utilisateur. |
| Public cible | 18 ans et plus (le plus simple : pas d'obligations liées aux enfants) |

## Sécurité des données (formulaire Play)

- Données collectées par le développeur : **aucune**.
- Données partagées avec des tiers : **aucune**.
- L'identifiant, le jeton de connexion et les réglages restent sur l'appareil et sur le serveur Jellyfin choisi par l'utilisateur, qui n'appartient pas au développeur.
- Chiffrement en transit : oui quand le serveur est en HTTPS. L'appli accepte aussi un serveur en HTTP sur le réseau local : répondre honnêtement que le chiffrement dépend du serveur de l'utilisateur.

## Déclarations à faire dans la Play Console

- **Service au premier plan « lecture multimédia »** : il garde la musique en lecture quand l'appli passe en arrière-plan. À déclarer aussi, avec une courte vidéo.
- **Service au premier plan « synchronisation de données »** : il sert aux téléchargements hors ligne. Google demande une courte vidéo montrant un téléchargement lancé par l'utilisateur et sa notification.
- **Accès à l'application pour l'examen** : l'appli exige un serveur. Fournir à Google l'adresse d'un serveur de démonstration et un compte de test, sinon l'examen échoue.
- **Android TV** : activer le format « Android TV » et fournir la bannière et des captures TV.

## Visuels

| Fichier | Usage |
|---|---|
| `visuels/icone-512.png` | Icône de la fiche |
| `visuels/banniere-1024x500.png` | Image de présentation |
| `visuels/banniere-tv-1280x720.png` | Bannière Android TV |
| captures téléphone, tablette, TV | À faire sur une bibliothèque de démonstration (voir `PUBLICATION.md`) |
