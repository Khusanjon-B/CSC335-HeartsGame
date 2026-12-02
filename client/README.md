# Java client

## Card images

`com.green.cards.CardImages` converts the server's card codes into reusable JavaFX face images. The helper loads all 52 faces at caller-selected widths and caches each code/width combination.

```java
Image card = CardImages.imageFor("QS", 120);
graphicsContext.drawImage(card, x, y); // Canvas
imageView.setImage(card);              // ImageView
```

Codes are case-insensitive and use ranks `2`-`10`, `J`, `Q`, `K`, `A` and suits `C`, `D`, `H`, `S`; invalid codes and non-positive or non-finite widths throw `IllegalArgumentException`. The original server code remains the API input; aces map to the artwork's `*_1.png` asset name.

The bundled images are the 2× PNG exports from [htdebeer/SVG-cards](https://github.com/htdebeer/SVG-cards), pinned to revision `6d88bf9c594997b82bc5668ab0877a4e9b717665`. They are loaded directly by JavaFX, avoiding an SVG renderer dependency; the tradeoff is that source art is rasterized at the upstream 2× size. Attribution and the upstream LGPL-2.1 license are included beside the image resources.

## Table preview

Choose **Try Demo Table** from the login screen to play an offline round without signing in or joining a lobby. Select three cards to pass, then select and play legal cards against simulated opponents. The demo deals locally and follows the passing order, opening lead, trick, and scoring rules in `HeartsServer/PROTOCOL.md`.

The same table handles live games: it sends `pass_cards` and `play_card` requests and renders the server's round, turn, card-play, trick-won, and scoring events. The final-results view supports `play_again` voting and leaving; a host can also use `disband_game` while a disconnected player has paused the game. Card movements are animated in both modes.
