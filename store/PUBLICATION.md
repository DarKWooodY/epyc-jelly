# Mise en ligne sur Google Play — où on en est

État au 28 novembre 2026, version 0.16.2.

## Ce qui est prêt

| Élément | État |
|---|---|
| Variante « Play Store » de l'appli (`gradlew distPlay`) | Faite : sans mise à jour intégrée ni permission d'installer des paquets, que Google interdit |
| Format demandé par Google (bundle `.aab`) | Fait : `dist/EPYC-Jelly-<version>-play.aab` |
| Version d'Android ciblée | Android 16 (API 36), à jour |
| Bibliothèques natives 64 bits alignées sur 16 Ko | Vérifié sur l'APK |
| Textes de la fiche, français et anglais | `fiche-play-store.md` |
| Politique de confidentialité | `confidentialite.md` |
| Icône 512, image de présentation 1024×500, bannière TV | `visuels/` |

## Ce qui bloque une mise en ligne immédiate

1. **Compte développeur.** À créer par toi : 25 $, vérification d'identité (pièce d'identité), quelques jours de délai possibles.
2. **Test fermé obligatoire.** Un compte personnel créé après novembre 2023 doit faire tester l'appli par au moins 12 personnes inscrites pendant 14 jours d'affilée avant de pouvoir demander la mise en production. Les comptes « organisation » en sont dispensés, mais demandent une société et un numéro D-U-N-S.
3. **Clé de signature Play.** L'appli est aujourd'hui signée avec une copie de la clé de débogage, que Google refuse. Il faut créer une vraie clé d'envoi.
4. **Serveur de démonstration.** Google examine l'appli : il lui faut un serveur Jellyfin joignable et un compte de test, avec du contenu libre de droits.
5. **Captures d'écran.** Elles ne doivent pas montrer d'affiches de films ou de séries du commerce. À faire sur la bibliothèque de démonstration (films libres de la fondation Blender, comme le fait l'appli officielle).
6. **Vidéo du téléchargement hors ligne.** Demandée par Google pour autoriser le service qui télécharge en arrière-plan.

## Licence : le dépôt ne peut pas devenir privé en l'état

L'appli contient deux morceaux sous licence « copyleft », qui obligent à fournir le code source à toute personne qui reçoit l'appli :

- le code de détection des capacités de l'appareil, repris de l'appli officielle Jellyfin pour Android TV (GPL-2.0) : dossier `playback/profile/` ;
- le décodeur audio FFmpeg empaqueté par Jellyfin (GPL-3.0), qui lit le DTS, le TrueHD, etc.

Tant qu'ils sont là, publier l'appli en gardant le code secret serait une violation de licence. Pour pouvoir fermer le code, il faudrait réécrire le premier et remplacer le second. Ce point n'est pas un avis juridique.

## Ce qui sera visible publiquement

- Le **nom de développeur** que tu choisis (il peut être différent de ton nom légal).
- L'**adresse e-mail de contact** de la fiche.
- Ton **nom légal et ton pays** sur le profil développeur.
- Si tu te déclares **« professionnel »** au sens de la loi européenne (c'est le cas dès qu'il y a une activité commerciale) : ton adresse postale et un téléphone deviennent publics. Les dons peuvent faire basculer dans cette catégorie : à vérifier avant d'ajouter le bouton.

## Ordre des étapes

1. Créer le compte Google dédié puis le compte développeur.
2. Créer la clé d'envoi et la ranger hors du dépôt.
3. Monter le serveur de démonstration et sa bibliothèque libre de droits.
4. Faire les captures (téléphone, tablette, TV) et la vidéo du téléchargement.
5. Créer la fiche, remplir les formulaires, envoyer le bundle en test fermé.
6. Recruter 12 testeurs, attendre 14 jours.
7. Demander l'accès à la production.
