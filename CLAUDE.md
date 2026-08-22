# Senior Memory

Application Android destinée à stimuler la mémoire d'une personne âgée via un jeu
basé sur les 26 lettres de l'alphabet.

## Stack technique

- **Langage** : Java uniquement (pas de Kotlin).
- **Commentaires et noms de variables/méthodes/classes** : en anglais.
- **minSdkVersion** : 23
- **targetSdkVersion** : récent (dernière version stable disponible côté Android SDK)
- **Contrainte matérielle** : l'app doit rester fluide et utilisable sur une
  Samsung Galaxy Tab S2 (Android 6/7), donc éviter les dépendances lourdes ou les
  API récentes non rétrocompatibles.

## Architecture

- Architecture volontairement simple : une seule Activity principale (`GameActivity`).
- Pas de Firebase, pas d'appel réseau : tout le fonctionnement est local.
- Pas de base de données distante ni de synchronisation cloud.

## Règles du jeu

1. L'utilisateur choisit une taille de grille via un contrôle dédié (de 2x2 à 5x5).
2. L'utilisateur règle un minuteur via un slider (de 1 à 60 secondes).
3. Au démarrage d'une manche, la grille affiche N lettres tirées aléatoirement
   parmi les 26 lettres de l'alphabet, sans doublon, une lettre par case
   (N = nombre de cases de la grille choisie).
4. Une fois le temps réglé écoulé, toutes les lettres de la grille sont masquées
   (les cases deviennent vides).
5. Une lettre cible, qui fait partie des lettres tirées, s'affiche au-dessus de
   la grille.
6. L'utilisateur touche une case : la lettre cachée derrière cette case est
   révélée.
7. Si la case touchée correspond à la lettre cible, un message de félicitations
   s'affiche, puis une nouvelle manche démarre automatiquement.
8. Si la case touchée ne correspond pas à la lettre cible, un message d'échec
   s'affiche, puis une nouvelle manche démarre automatiquement.

## Priorités UX

- Interface la plus simple possible.
- Gros boutons et gros texte, faciles à lire et à toucher pour une personne âgée.
- Éviter toute complexité visuelle ou interaction ambiguë.

## Workflow de test

- Ne jamais lancer soi-même l'application : pas de build/run automatique,
  pas de commande gradle `installDebug` ou équivalent, pas de tentative
  d'ouverture d'émulateur.
- Les tests manuels de l'interface et du comportement du jeu sont effectués
  uniquement par l'utilisateur, directement sur son appareil ou son
  émulateur via Android Studio.
- Se contenter de vérifier que le code compile si un moyen simple de le
  faire est disponible (ex: `./gradlew compileDebugJava` ou équivalent),
  sans aller au-delà de la compilation.
