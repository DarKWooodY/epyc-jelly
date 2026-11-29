# Mise en ligne sur Google Play — où on en est

État au 28 novembre 2026, version 0.21.

## Ce qui est prêt

| Élément | État |
|---|---|
| Compte Google dédié et compte développeur « Dodo Epyc Apps » | Créés par le propriétaire ; vérification d'identité en cours le 28 novembre |
| Variante « Play Store » de l'appli (`gradlew distPlay`) | Faite : sans mise à jour intégrée ni permission d'installer des paquets, que Google interdit |
| Format demandé par Google (bundle `.aab`) | Fait : `dist/EPYC-Jelly-<version>-play.aab` |
| Clé d'envoi Play | Créée, hors du dépôt. Le bundle est signé avec elle (vérifié). À sauvegarder ailleurs que sur le PC |
| Version d'Android ciblée | Android 16 (API 36), à jour |
| Bibliothèques natives 64 bits alignées sur 16 Ko | Vérifié sur l'APK |
| Langues de l'appli | Anglais (base), français, espagnol, allemand |
| Textes de la fiche, dans les quatre langues | `fiche-play-store.md` |
| Politique de confidentialité | https://epycjelly.com/privacy/ (généré depuis `confidentialite.md`) |
| Icône 512, image de présentation 1024×500, bannière TV | `visuels/` |
| Serveur de démonstration local, films libres uniquement | Sur le PC de développement ; sert aux captures |
| Captures TV, téléphone et tablette par langue | `captures/`, refaites par `captures/all.sh` |
| Icône et en-tête du compte développeur | `dodo-epyc-apps/` |

## Ce qui reste avant la mise en ligne

1. **Test fermé obligatoire.** Un compte personnel créé après novembre 2023 doit faire tester l'appli par au moins 12 personnes inscrites pendant 14 jours d'affilée avant de pouvoir demander la mise en production.
2. **Serveur de démonstration joignable par Google.** Celui des captures ne tourne que sur le PC de développement. Pour l'examen, Google a besoin d'une adresse accessible depuis Internet et d'un compte de test.
3. **Vidéos demandées par Google** pour les deux services en arrière-plan : un téléchargement hors ligne, et la musique qui continue en arrière-plan.
4. **Bouton de don**, et la vérification du statut « professionnel » qu'il peut entraîner.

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

1. Attendre la validation d'identité du compte développeur.
2. Créer l'appli dans la Play Console, avec l'anglais comme langue par défaut, puis ajouter les trois traductions de la fiche.
3. Envoyer le bundle en test interne, vérifier l'installation depuis le Play Store.
4. Mettre un serveur de démonstration en ligne pour l'examen, tourner les deux vidéos.
5. Remplir les formulaires (sécurité des données, classification, déclarations de services).
6. Passer en test fermé, recruter 12 testeurs, attendre 14 jours.
7. Demander l'accès à la production.
