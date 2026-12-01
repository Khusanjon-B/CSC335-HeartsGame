package com.green.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

class HeartsGameTest {
    @Test
    void passingMovesThreeCardsInProtocolDirectionAndPreservesHandSizes() {
        HeartsGame game = new HeartsGame(new Random(7));
        List<String> localCards = game.hand(0).subList(0, 3);

        HeartsGame.PassPlan pass = game.createPassPlan(localCards);

        assertEquals("left", game.passDirection());
        assertTrue(pass.cardsReceivedBy(1).containsAll(localCards));
        game.applyPassPlan(pass);
        assertEquals(HeartsGame.Phase.PLAYING, game.phase());
        assertTrue(game.hand(0).containsAll(pass.cardsReceivedBy(0)));
        for (int seat = 0; seat < 4; seat++) {
            assertEquals(13, game.hand(seat).size());
            assertEquals(13, new HashSet<>(game.hand(seat)).size());
        }
    }

    @Test
    void firstTurnLeadsTwoOfClubsAndACompleteRoundScoresTwentySixPoints() {
        HeartsGame game = new HeartsGame(new Random(21));
        game.applyPassPlan(game.createPassPlan(game.hand(0).subList(0, 3)));

        assertEquals(List.of("2C"), game.legalCards(game.currentSeat()));

        while (game.phase() == HeartsGame.Phase.PLAYING) {
            int seat = game.currentSeat();
            List<String> legalCards = game.legalCards(seat);
            assertTrue(!legalCards.isEmpty());
            game.playCard(seat, legalCards.get(0));
            if (game.phase() == HeartsGame.Phase.TRICK_COMPLETE) {
                game.finishTrick();
            }
        }

        assertTrue(game.phase() == HeartsGame.Phase.ROUND_OVER
            || game.phase() == HeartsGame.Phase.GAME_OVER);
        int roundScore = game.roundPoints().stream().mapToInt(Integer::intValue).sum();
        int matchScore = game.scores().stream().mapToInt(Integer::intValue).sum();
        assertTrue(roundScore == 26 || roundScore == 78);
        assertEquals(roundScore, matchScore);
    }

    @Test
    void holdRoundSkipsPassingAndStartsWithTwoOfClubsHolder() {
        HeartsGame game = new HeartsGame(new Random(12));
        for (int round = 1; round <= 3; round++) {
            game.applyPassPlan(game.createPassPlan(game.hand(0).subList(0, 3)));
            finishRound(game);
            game.startNextRound();
        }

        assertEquals("hold", game.passDirection());
        assertEquals(HeartsGame.Phase.PLAYING, game.phase());
        assertEquals(List.of("2C"), game.legalCards(game.currentSeat()));
    }

    private static void finishRound(HeartsGame game) {
        while (game.phase() == HeartsGame.Phase.PLAYING) {
            List<String> legalCards = game.legalCards(game.currentSeat());
            game.playCard(game.currentSeat(), legalCards.get(0));
            if (game.phase() == HeartsGame.Phase.TRICK_COMPLETE) {
                game.finishTrick();
            }
        }
    }
}
