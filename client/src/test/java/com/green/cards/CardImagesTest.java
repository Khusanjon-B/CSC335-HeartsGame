package com.green.cards;

import javafx.scene.image.Image;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CardImagesTest {
    @Test
    void mapsEveryServerCardCodeToAnAsset() {
        String[] suits = {"C", "D", "H", "S"};
        String[] assetSuits = {"club", "diamond", "heart", "spade"};
        String[] ranks = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};
        String[] assetRanks = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "jack", "queen", "king"};

        for (int suit = 0; suit < suits.length; suit++) {
            for (int rank = 0; rank < ranks.length; rank++) {
                String path = "/com/green/cards/images/"
                        + assetSuits[suit] + "_" + assetRanks[rank] + ".png";
                assertEquals(path, CardImages.resourcePathFor(ranks[rank] + suits[suit]));
                assertNotNull(CardImages.class.getResource(path));
            }
        }
    }

    @Test
    void loadsAndCachesImagesAtTheRequestedWidth() {
        Image image = CardImages.imageFor("AS", 80);

        assertEquals(80, image.getWidth(), 0.1);
        assertEquals(80 * 244.640 / 169.075, image.getHeight(), 1);
        assertSame(image, CardImages.imageFor("as", 80));
    }

    @Test
    void normalizesServerCodesWithoutChangingTheirMeaning() {
        assertEquals(
                "/com/green/cards/images/heart_10.png",
                CardImages.resourcePathFor(" 10h "));
    }

    @Test
    void rejectsCodesOutsideTheServerCardFormat() {
        for (String invalidCode : new String[]{"", "1C", "TC", "11S", "QSX"}) {
            assertThrows(IllegalArgumentException.class, () -> CardImages.resourcePathFor(invalidCode));
        }
        assertThrows(IllegalArgumentException.class, () -> CardImages.resourcePathFor(null));
        assertThrows(IllegalArgumentException.class, () -> CardImages.imageFor("AS", 0));
        assertThrows(IllegalArgumentException.class, () -> CardImages.imageFor("AS", Double.NaN));
    }
}
