# Journal du test fermé Google Play

Sert à répondre au questionnaire « demande d'accès à la production » de la Play Console :
comment le test s'est passé, ce que les testeurs ont remonté, ce qui a été corrigé ou amélioré grâce à eux.
Une ligne par retour, avec la version qui le corrige. Les testeurs ne sont pas nommés.

- Piste : test fermé, liste « EPYC Jelly testeurs » (12 testeurs ou plus)
- Début : 29 novembre 2026 (0.24.0), fin des 14 jours vers le 13 décembre 2026
- Appareils vus pendant le test : téléphones Android, tablette, Nvidia Shield, Google TV Streamer

## Retours et corrections

| Date | Retour (appareil) | Ce qui a été fait | Version |
|---|---|---|---|
| 30/11 | Le dernier épisode regardé sur un autre appareil n'apparaît pas tant qu'on ne relance pas l'app (téléphone) | Bouton « Actualiser » dans la barre du haut, accueil rechargé à chaque retour dans l'app, bibliothèques rechargées aussi | 0.25.0 |
| 30/11 | Les mentions légales n'étaient pas accessibles dans la version Play Store | Écran « À propos et mentions légales » toujours présent dans les Réglages | 0.25.0 |
| 30/11 | L'app n'apparaît pas pour une Nvidia Shield, « appareil non compatible » sur un Google TV Streamer | Format Android TV activé dans la Play Console, examen TV validé le 1er décembre | Console (1/12) |
| 01/12 | « Invalid HTTP status in response: 400 » en ouvrant une photo d'une bibliothèque photos (TV) | Visionneuse photo plein écran : gauche/droite pour naviguer, OK pour un diaporama | 0.26.0 |
| 01/12 | Visionneuse : « 1/1 » dans un dossier de plusieurs photos, le diaporama ne défile pas (TV) | La visionneuse reprend le dossier affiché dans la grille (et retrouve le vrai dossier de la photo en secours) | 0.26.1 |
| 01/12 | Diaporama : pouvoir choisir le temps de défilement (TV) | Haut/bas règle la durée par photo (3, 5, 10, 20 ou 30 s), affichée en bas de l'écran | 0.26.1 |
| 01/12 | Vidéos d'un dossier photos : trop de clics pour les lancer (TV) | Les vidéos personnelles démarrent directement au clic, sans passer par la fiche | 0.26.1 |
| 01/12 | Le diaporama ne passe pas à la photo suivante (TV) | Le passage automatique s'annulait lui-même en cours d'animation : il attend maintenant que la photo soit posée et avance sans s'interrompre | 0.26.2 |
| 01/12 | Vidéos d'un dossier photos : impossible de passer à la suite après une vidéo, vidéos en fin de dossier absentes de la visionneuse (TV) | Les vidéos font partie de la visionneuse (vignette + bouton lecture, OK pour lire) ; à la fin de la vidéo on revient au dossier, et le diaporama lit les vidéos puis continue | 0.26.2 |
| 01/12 | Dossier photos : on ne distingue pas les vidéos des photos sur les miniatures (TV) | Petit badge caméra sur les miniatures des vidéos | 0.26.3 |
| 01/12 | Une vidéo choisie dans le dossier démarre tout de suite au lieu de s'ouvrir sur sa vignette (TV) | La vidéo s'ouvre sur sa vignette dans la visionneuse, OK pour la lire | 0.26.3 |
| 01/12 | Trop d'icônes en haut à droite, le bouton profil est coupé sur téléphone ; pas d'heure visible sur la TV (téléphone, TV) | « Actualiser » passe en première ligne des réglages (retour à l'accueil rechargé) ; l'heure s'affiche sous les icônes sur TV | 0.27.0 |
| 05/12 | Pas de bouton pour voir la bande-annonce YouTube sur la fiche d'un film ou d'une série (TV, téléphone) | Bouton « Bande-annonce » quand le serveur connaît une bande-annonce en ligne : il ouvre l'app YouTube ; un épisode propose celle de sa série | 0.28.0 |
| 07/12 | Bande-annonce : YouTube s'ouvre sur son accueil sans lancer la vidéo ; bouton présent même quand la vidéo n'existe plus (TV) | La vidéo est ouverte directement dans l'app YouTube de la TV (Android TV, Fire TV) ou du téléphone ; le bouton n'apparaît que si YouTube confirme que la vidéo peut être regardée | 0.28.1 |
| 07/12 | Carré gris sur la droite à l'ouverture (tous appareils) | Les cartes d'attente de l'accueil ne sont plus écrasées en carré au bord droit ; barres système sombres (plus de bande grise en paysage sur téléphone) | 0.28.2 |
| 07/12 | Retour arrière dans les listes de films/séries : saut de lignes, pas revenu au bon endroit | Chaque écran garde ce qu'il a chargé tant qu'il est dans l'historique : retour instantané sur le même titre, mise à jour sur place (vu / non vu) | 0.28.2 |
| 07/12 | Navigation à la télécommande pas toujours calée | Haut depuis la page mène à l'onglet de la page ; bas revient sur la carte quittée ; chaque rangée retient sa position ; bas en fin de grille ne saute plus sur l'alphabet | 0.28.2 |
| 11/12 | Téléphone avec boutons de navigation : la barre réapparaît au passage à l'épisode suivant | Le lecteur garde le plein écran et le paysage d'un épisode à l'autre, et recache les barres au retour dans l'app | 0.28.4 |
| 01/12 | Impossible d'avancer dans un morceau de musique au doigt ou à la télécommande | La barre de progression de la musique se déplace au doigt (glisser avec aperçu) et à la télécommande (±10 s) | 0.26.0 |

## Versions publiées sur la piste de test fermé

| Version | Date | Résumé |
|---|---|---|
| 0.24.0 | 29/11 | Première version du test fermé |
| 0.25.0 | 30/11 | Actualisation rapide, mentions légales |
| 0.26.0 | 01/12 | Visionneuse photo, barre de progression musique |
| 0.26.1 | 01/12 | Diaporama sur tout le dossier, durée réglable, vidéos perso lancées en un clic |
| 0.26.2 | 01/12 | Diaporama qui défile, vidéos intégrées à la visionneuse |
| 0.26.3 | 01/12 | Badge vidéo sur les miniatures, vidéo ouverte sur sa vignette |
| 0.27.0 | 01/12 | Barre du haut allégée (Actualiser dans les réglages), heure sur TV |
| 0.28.0 | 05/12 | Bande-annonce YouTube sur les fiches |
| 0.28.1 | 07/12 | Bande-annonce ouverte sur la bonne vidéo, bouton masqué si elle n'existe plus |
| 0.28.2 | 07/12 | Carré gris au lancement, retour au bon endroit dans les listes, navigation télécommande recalée |
| 0.28.3 | 10/12 | Code et mises à jour déplacés vers le compte GitHub dodoepycapps (l'ancienne adresse redirige) |
| 0.28.4 | 11/12 | Plein écran gardé d'un épisode à l'autre sur téléphone (barre de navigation qui réapparaissait) |

## Éléments pour le questionnaire

- **Comment les testeurs ont été recrutés :** famille et proches qui utilisent un serveur Jellyfin, sur téléphone, tablette et TV.
- **Comment les retours ont été collectés :** directement (messages, captures d'écran), puis reproduits et corrigés.
- **Ce que le test a changé :** voir le tableau ci-dessus (à compléter jusqu'à la fin du test).
