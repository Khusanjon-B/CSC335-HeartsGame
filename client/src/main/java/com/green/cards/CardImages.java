package com.green.cards;

import javafx.scene.image.Image;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads card faces by the same rank/suit codes used by the game server.
 *
 * <p>For example, draw {@code CardImages.imageFor("QS", 120)} on a Canvas,
 * or pass it to an {@code ImageView}. The requested width is in JavaFX
 * logical pixels; the image height is scaled to preserve the card's ratio.</p>
 */
public final class CardImages {
    private static final String RESOURCE_DIRECTORY = "/com/green/cards/images/";
    private static final Map<ImageKey, Image> CACHE = new ConcurrentHashMap<>();

    private CardImages() {
    }

    /**
     * Returns the face image for a server card code at the requested width.
     * Codes are case-insensitive; valid ranks are 2-10, J, Q, K, and A, and
     * valid suits are C, D, H, and S.
     *
     * @param cardCode card code such as {@code 2C}, {@code 10H}, or {@code QS}
     * @param width desired image width in logical pixels
     * @return the cached or newly loaded JavaFX image
     * @throws IllegalArgumentException if the code is invalid or width is not finite and positive
     * @throws IllegalStateException if the bundled image cannot be loaded
     */
    public static Image imageFor(String cardCode, double width) {
        if (!Double.isFinite(width) || width <= 0) {
            throw new IllegalArgumentException("Card image width must be finite and greater than zero");
        }

        String normalizedCode = normalizeCode(cardCode);
        ImageKey key = new ImageKey(normalizedCode, width);
        return CACHE.computeIfAbsent(key, CardImages::loadImage);
    }

    static String resourcePathFor(String cardCode) {
        String normalizedCode = normalizeCode(cardCode);
        String rank = normalizedCode.substring(0, normalizedCode.length() - 1);
        String suit = switch (normalizedCode.charAt(normalizedCode.length() - 1)) {
            case 'C' -> "club";
            case 'D' -> "diamond";
            case 'H' -> "heart";
            case 'S' -> "spade";
            default -> throw invalidCode(cardCode);
        };
        String assetRank = switch (rank) {
            case "A" -> "1";
            case "J" -> "jack";
            case "Q" -> "queen";
            case "K" -> "king";
            case "2", "3", "4", "5", "6", "7", "8", "9", "10" -> rank;
            default -> throw invalidCode(cardCode);
        };
        return RESOURCE_DIRECTORY + suit + "_" + assetRank + ".png";
    }

    private static String normalizeCode(String cardCode) {
        if (cardCode == null) {
            throw invalidCode(null);
        }
        String code = cardCode.trim().toUpperCase(Locale.ROOT);
        if ((code.length() != 2 && code.length() != 3)
                || !isValidRank(code.substring(0, code.length() - 1))
                || "CDHS".indexOf(code.charAt(code.length() - 1)) < 0) {
            throw invalidCode(cardCode);
        }
        return code;
    }

    private static boolean isValidRank(String rank) {
        return switch (rank) {
            case "A", "J", "Q", "K", "2", "3", "4", "5", "6", "7", "8", "9", "10" -> true;
            default -> false;
        };
    }

    private static IllegalArgumentException invalidCode(String cardCode) {
        return new IllegalArgumentException("Invalid card code: " + cardCode);
    }

    private static Image loadImage(ImageKey key) {
        String resourcePath = resourcePathFor(key.cardCode());
        URL resource = CardImages.class.getResource(resourcePath);
        if (resource == null) {
            throw new IllegalStateException("Card image resource not found: " + resourcePath);
        }

        try (InputStream stream = resource.openStream()) {
            Image image = new Image(stream, key.width(), 0, true, true);
            if (image.isError()) {
                throw new IllegalStateException("Could not load card image: " + resourcePath, image.getException());
            }
            return image;
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read card image: " + resourcePath, exception);
        }
    }

    private record ImageKey(String cardCode, double width) {
    }
}
