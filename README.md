# EPYC Jelly

Un client Jellyfin pour Android TV et Fire TV, pensé pour le salon : accueil dynamique, fond qui suit
le titre survolé, extraits et musiques d'ambiance, lecture directe.

Site : https://epycjelly.com

Projet personnel, non affilié à Jellyfin. L'interface s'inspire du thème
[Abyss](https://github.com/AumGupta/abyss-jellyfin) pour Jellyfin Web.

## Installer

Télécharge le fichier `.apk` de la [dernière version](../../releases/latest) et ouvre-le sur l'appareil
(il faut autoriser l'installation d'applications inconnues). L'app propose ensuite elle-même les
mises à jour.

Au premier lancement : adresse du serveur Jellyfin, puis identifiant et mot de passe, ou le code de
connexion rapide à valider depuis un autre appareil.

## Ce que fait l'app

- Accueil avec « Continuer à regarder », ajouts récents par bibliothèque, fond et extrait du titre survolé
- Fiches films et séries, saisons, épisodes, distribution, titres similaires
- Bibliothèques avec tri, filtres et genres ; recherche
- Lecteur : lecture directe ou transcodage, pistes audio, sous-titres (ASS compris), saut d'intro,
  épisode suivant, fréquence d'écran adaptée au film, explication du transcodage
- Badges qualité (4K, Dolby Vision, Atmos…) et langues disponibles
- Réglages : qualité maximale, langues préférées, taille et fond des sous-titres, ambiance

Pas encore là : TV en direct, musique, SyncPlay, mise en page téléphone.

## Compiler

Il faut un JDK 21 et le SDK Android (plateforme 37). `local.properties` (non versionné) contient :

```properties
sdk.dir=<chemin du SDK Android>
# facultatif : sorties de build hors du dossier source
epyc.buildRoot=<dossier>
# facultatif : clé de signature des versions publiées
epyc.keystore=<fichier>
epyc.keystorePassword=<mot de passe>
epyc.keyAlias=<alias>
epyc.keyPassword=<mot de passe>
```

```sh
./gradlew dist    # produit dist/EPYC-Jelly-<version>.apk
```

Le logo se régénère avec `design/build-assets.sh --render` (Blender et Chrome requis).

## Licence

GPL-2.0, voir [LICENSE](LICENSE). Le dossier `app/src/main/kotlin/app/epyc/jelly/playback/profile`
reprend du code de [jellyfin-androidtv](https://github.com/jellyfin/jellyfin-androidtv) (GPL-2.0).
La police Google Sans Flex est distribuée sous licence SIL OFL, voir `licenses/`.
