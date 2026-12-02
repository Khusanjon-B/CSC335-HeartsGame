package com.green;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class MessageFormatterGameTest {
    @Test
    void passRequestCarriesThreeCardCodes() {
        var request = JsonParser.parseString(
            MessageFormatter.passCards(List.of("QD", "10S", "JH"))).getAsJsonObject();

        assertEquals("pass_cards", request.get("command").getAsString());
        assertEquals(List.of("QD", "10S", "JH"), request.getAsJsonArray("cards")
            .asList().stream().map(element -> element.getAsString()).toList());
    }

    @Test
    void playRequestCarriesTheSelectedCardCode() {
        var request = JsonParser.parseString(MessageFormatter.playCard("QS")).getAsJsonObject();

        assertEquals("play_card", request.get("command").getAsString());
        assertEquals("QS", request.get("card").getAsString());
    }

    @Test
    void passRequestRejectsAnInvalidSelectionCount() {
        assertThrows(IllegalArgumentException.class,
            () -> MessageFormatter.passCards(List.of("QD", "10S")));
    }

    @Test
    void playAgainDefaultsToYesAndCanExplicitlyVoteNo() {
        var yesVote = JsonParser.parseString(MessageFormatter.playAgain(true)).getAsJsonObject();
        var noVote = JsonParser.parseString(MessageFormatter.playAgain(false)).getAsJsonObject();

        assertEquals("play_again", yesVote.get("command").getAsString());
        assertEquals(false, yesVote.has("vote"));
        assertEquals(false, noVote.get("vote").getAsBoolean());
    }

    @Test
    void disbandRequestUsesTheProtocolCommand() {
        var request = JsonParser.parseString(MessageFormatter.disbandGame()).getAsJsonObject();

        assertEquals("disband_game", request.get("command").getAsString());
    }
}
