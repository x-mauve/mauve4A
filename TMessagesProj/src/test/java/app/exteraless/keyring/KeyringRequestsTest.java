package app.exteraless.keyring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import app.exteraless.keyring.KeyringMark.Last;
import app.exteraless.keyring.KeyringRequests.Offer;
import app.exteraless.keyring.KeyringRequests.Outcome;
import app.exteraless.keyring.KeyringRequests.Reaction;
import app.exteraless.keyring.KeyringRequests.Step;

public class KeyringRequestsTest {

    private static final KeyringMark ASKS = new KeyringMark(true, Last.NONE);
    private static final KeyringMark ASKS_AGAIN = new KeyringMark(true, Last.BAD);
    private static final KeyringMark ASKS_NEXT = new KeyringMark(true, Last.OK);
    private static final KeyringMark OK = new KeyringMark(false, Last.OK);
    private static final KeyringMark BAD = new KeyringMark(false, Last.BAD);

    /** The message that asks in most tests, and its date. */
    private static final int A = 10, B = 11, DATE = 1000;

    private final FakeAccount account = new FakeAccount();
    private long now = 5_000_000;
    private final KeyringRequests requests = new KeyringRequests(account, () -> now);

    // What opens by itself

    @Test
    public void theModeDecidesWhatOpens() {
        assertEquals(Step.SHEET, live(A, DATE, ASKS).step());
        account.mode = KeyringMode.AUTOMATIC;
        assertEquals(Step.CONFIRM, live(B, DATE + 1, ASKS).step());
        assertTrue(requests.pill());
    }

    @Test
    public void offIsOnlyThePill() {
        account.mode = KeyringMode.OFF;
        assertSame(Reaction.NOTHING, live(A, DATE, ASKS));
        assertTrue(requests.pill());
        assertTrue(requests.canEnter(requests.request()));
    }

    @Test
    public void openingTheChatOnlyShowsThePill() {
        account.mode = KeyringMode.AUTOMATIC;
        assertSame(Reaction.NOTHING, loaded(A, DATE, ASKS));
        assertTrue(requests.pill());
        // It is still the request that stood when the chat was opened
        assertSame(Reaction.NOTHING, live(A, DATE + 5, ASKS));
        assertTrue(requests.pill());
    }

    @Test
    public void nothingAppearsWithoutAPhraseThatMayBeUsed() {
        for (Runnable change : new Runnable[]{() -> account.saved = false, () -> account.rejected = true,
                () -> account.paused = true}) {
            FakeAccount before = new FakeAccount();
            account.set(before);
            change.run();
            KeyringRequests fresh = new KeyringRequests(account, () -> now);
            assertSame(Reaction.NOTHING, fresh.onMessage(A, DATE, ASKS, true));
            assertFalse(fresh.pill());
            assertFalse(fresh.canEnter(fresh.request()));
            // The pill comes, but the request is no longer news
            account.set(before);
            assertTrue(fresh.pill());
            assertSame(Reaction.NOTHING, fresh.onMessage(A, DATE + 1, ASKS, true));
        }
    }

    @Test
    public void theSameRequestOpensNothingAgain() {
        live(A, DATE, ASKS);
        int request = requests.request();
        requests.declined();
        assertSame(Reaction.NOTHING, live(A, DATE, ASKS));
        assertSame(Reaction.NOTHING, live(A, DATE + 5, ASKS));
        assertSame(Reaction.NOTHING, loaded(A, DATE + 5, ASKS));
        assertTrue(requests.pill());
        assertEquals(request, requests.request());
        assertTrue(requests.canEnter(request));
    }

    @Test
    public void aRequestThatEndedMakesRoomForANewOne() {
        live(A, DATE, ASKS);
        assertSame(Reaction.NOTHING, live(A, DATE + 1, KeyringMark.NONE));
        assertOver();
        assertEquals(Step.SHEET, live(A, DATE + 2, ASKS).step());
        requests.onDeleted(A);
        assertOver();
        assertEquals(Step.SHEET, live(B, DATE + 3, ASKS).step());
    }

    @Test
    public void otherMessagesDontEndARequest() {
        live(A, DATE, ASKS);
        live(B, DATE + 1, KeyringMark.NONE);
        requests.onDeleted(B);
        assertTrue(requests.pill());
    }

    // Old and late news

    @Test
    public void anOldScreenDoesntTakeOver() {
        live(B, DATE, ASKS);
        int request = requests.request();
        assertSame(Reaction.NOTHING, live(A, DATE - 1, ASKS));
        assertEquals(request, requests.request());
        // The same second: the message sent later asked later
        assertSame(Reaction.NOTHING, live(A, DATE, ASKS));
        assertEquals(request, requests.request());
        live(B, DATE + 1, KeyringMark.NONE);
        assertOver();
    }

    @Test
    public void theOneThatAskedLastCounts() {
        live(A, DATE, ASKS);
        int first = requests.request();
        assertEquals(Step.SHEET, live(B, DATE + 1, ASKS).step());
        assertNotEquals(first, requests.request());
        assertFalse(requests.canEnter(first));
        // The end of the old one changes nothing
        live(A, DATE + 5, KeyringMark.NONE);
        assertTrue(requests.pill());
        // News about the current one count, even if they are older than that
        live(B, DATE + 3, KeyringMark.NONE);
        assertOver();
    }

    @Test
    public void anOldRequestThatAsksAgainOpensNothing() {
        live(A, DATE, ASKS);
        live(B, DATE + 1, ASKS);
        assertSame(Reaction.NOTHING, live(A, DATE + 2, ASKS));
        assertTrue(requests.pill());
    }

    @Test
    public void lateNewsDontBringARequestBack() {
        live(A, DATE, ASKS);
        live(A, DATE + 1, KeyringMark.NONE);
        assertSame(Reaction.NOTHING, live(A, DATE, ASKS));
        assertOver();
        assertSame(Reaction.NOTHING, live(A, DATE + 1, ASKS));
        assertOver();
        requests.onDeleted(B);
        assertSame(Reaction.NOTHING, live(B, DATE + 5, ASKS));
        assertOver();
    }

    @Test
    public void lateNewsOfTheSameMessageDontEndIt() {
        live(A, DATE, ASKS);
        assertSame(Reaction.NOTHING, live(A, DATE - 1, KeyringMark.NONE));
        assertTrue(requests.pill());
    }

    // The confirmation takes a while

    @Test
    public void confirmedTooLateSendsNothing() {
        live(A, DATE, ASKS);
        int request = requests.request();
        assertTrue(requests.canEnter(request));
        account.paused = true;
        assertFalse(requests.canEnter(request));
        account.paused = false;
        account.saved = false;
        assertFalse(requests.canEnter(request));
        account.saved = true;
        account.rejected = true;
        assertFalse(requests.canEnter(request));
        account.rejected = false;
        assertTrue(requests.canEnter(request));

        live(A, DATE + 1, KeyringMark.NONE);
        assertFalse(requests.canEnter(request));
        assertFalse(requests.canEnter(requests.request()));

        live(A, DATE + 2, ASKS);
        request = requests.request();
        live(B, DATE + 3, ASKS);
        assertFalse(requests.canEnter(request));

        request = requests.request();
        requests.onDeleted(B);
        assertFalse(requests.canEnter(request));
    }

    @Test
    public void aConfirmationDoesntPassToTheNextRequestOfTheSameMessage() {
        live(A, DATE, ASKS);
        int request = requests.request();
        live(A, DATE + 1, KeyringMark.NONE);
        live(A, DATE + 2, ASKS);
        assertFalse(requests.canEnter(request));
        assertTrue(requests.canEnter(requests.request()));
    }

    @Test
    public void closingTheChatStopsEverything() {
        live(A, DATE, ASKS);
        int request = requests.request();
        KeyringPhrase typed = type("test phrase");
        requests.close();
        assertOver();
        assertFalse(requests.canEnter(request));
        assertWiped(typed);
        assertSame(Reaction.NOTHING, live(B, DATE + 1, ASKS));
        assertOver();
        assertEquals(-1, requests.nextCheckIn());
    }

    // The phrase was sent

    @Test
    public void neverEntersTwiceForOneRequest() {
        account.mode = KeyringMode.AUTOMATIC;
        assertEquals(Step.CONFIRM, live(A, DATE, ASKS).step());
        int request = requests.request();
        requests.sending();
        // A second confirmation, of a double tap, finds the phrase on its way
        assertFalse(requests.canEnter(request));
        assertFalse(requests.pill());
        requests.sent();
        assertFalse(requests.canEnter(request));
        assertFalse(requests.pill());
        assertSame(Reaction.NOTHING, live(A, DATE + 1, ASKS));
        Reaction answer = live(A, DATE + 2, ASKS_AGAIN);
        assertEquals(new Reaction(Step.NOTHING, Outcome.REJECTED, Offer.NONE), answer);
        assertFalse(requests.canEnter(request));
        assertSame(Reaction.NOTHING, live(A, DATE + 3, ASKS));
    }

    @Test
    public void aRejectedPhraseStopsEverything() {
        account.mode = KeyringMode.AUTOMATIC;
        live(A, DATE, ASKS);
        send();
        // The bot asks again in a new message, and the rejection isn't written down yet
        assertEquals(new Reaction(Step.NOTHING, Outcome.REJECTED, Offer.NONE), live(B, DATE + 1, ASKS_AGAIN));
        assertFalse(requests.pill());
        assertFalse(requests.canEnter(requests.request()));
        assertSame(Reaction.NOTHING, live(12, DATE + 2, ASKS));
        assertFalse(requests.pill());
        account.rejected = true;
        assertFalse(requests.pill());
        // Replaced
        account.rejected = false;
        assertTrue(requests.pill());
        assertEquals(Step.CONFIRM, live(13, DATE + 3, ASKS).step());
    }

    @Test
    public void aWrongPhraseTypedByHandOpensNothing() {
        account.mode = KeyringMode.AUTOMATIC;
        live(A, DATE, ASKS);
        type("test phrase");
        assertSame(Reaction.NOTHING, live(A, DATE + 1, ASKS_AGAIN));
        assertTrue(requests.pill());
        assertSame(Reaction.NOTHING, live(B, DATE + 2, ASKS_AGAIN));
        assertTrue(requests.pill());
        assertSame(Reaction.NOTHING, live(B, DATE + 3, ASKS));
    }

    @Test
    public void theArchiveIsShut() {
        live(A, DATE, ASKS);
        send();
        assertEquals(Outcome.REJECTED, live(A, DATE + 1, BAD).outcome());
        assertOver();
    }

    @Test
    public void acceptedIsSaidOnce() {
        live(A, DATE, ASKS);
        send();
        assertEquals(new Reaction(Step.NOTHING, Outcome.ACCEPTED, Offer.NONE), live(A, DATE + 1, OK));
        assertOver();
        assertSame(Reaction.NOTHING, live(A, DATE + 2, OK));
        assertSame(Reaction.NOTHING, live(A, DATE + 3, BAD));
        assertEquals(-1, requests.nextCheckIn());
    }

    @Test
    public void theResultMayComeInAnotherMessage() {
        live(A, DATE, ASKS);
        int request = requests.request();
        send();
        assertEquals(Outcome.ACCEPTED, live(B, DATE + 1, OK).outcome());
        // The bot has moved on, although the old message still asks
        assertOver();
        assertFalse(requests.canEnter(request));
        assertSame(Reaction.NOTHING, loaded(A, DATE, ASKS));
        assertOver();
    }

    @Test
    public void theNextScreenMayAskAgain() {
        account.mode = KeyringMode.AUTOMATIC;
        live(A, DATE, ASKS);
        send();
        assertEquals(new Reaction(Step.CONFIRM, Outcome.ACCEPTED, Offer.NONE), live(B, DATE + 1, ASKS_NEXT));
    }

    @Test
    public void theAnswerMayOvertakeTheConnection() {
        live(A, DATE, ASKS);
        requests.sending();
        assertEquals(Outcome.REJECTED, live(A, DATE + 1, ASKS_AGAIN).outcome());
        requests.sent();
        assertEquals(-1, requests.nextCheckIn());
        now += KeyringRequests.ANSWER_TIME;
        assertSame(Reaction.NOTHING, requests.onTime());
        assertFalse(requests.pill());
    }

    @Test
    public void anOldResultIsNoAnswer() {
        live(A, DATE, ASKS);
        type("test phrase");
        live(A, DATE + 1, ASKS_AGAIN);
        send();
        // The same version of the message, loaded once more
        assertSame(Reaction.NOTHING, loaded(A, DATE + 1, ASKS_AGAIN));
        assertSame(Reaction.NOTHING, loaded(B, DATE, OK));
        assertSame(Reaction.NOTHING, loaded(B, DATE, BAD));
        assertFalse(requests.pill());
        // It arrived just now: two wrong phrases within a second
        assertEquals(Outcome.REJECTED, live(A, DATE + 1, ASKS_AGAIN).outcome());
    }

    @Test
    public void theAnswerCountsWithAPromptOverTheChat() {
        live(A, DATE, ASKS);
        send();
        assertEquals(Outcome.REJECTED, loaded(A, DATE + 1, ASKS_AGAIN).outcome());
    }

    @Test
    public void aResultWithoutSendingMeansNothing() {
        assertSame(Reaction.NOTHING, live(A, DATE, OK));
        assertSame(Reaction.NOTHING, live(A, DATE + 1, BAD));
        live(A, DATE + 2, ASKS);
        assertSame(Reaction.NOTHING, live(A, DATE + 3, ASKS_AGAIN));
        requests.sending();
        requests.failed();
        assertSame(Reaction.NOTHING, live(A, DATE + 4, ASKS_AGAIN));
        assertTrue(requests.pill());
    }

    @Test
    public void silenceIsNotedOnceAndThePillReturns() {
        live(A, DATE, ASKS);
        send();
        assertEquals(KeyringRequests.ANSWER_TIME, requests.nextCheckIn());
        now += KeyringRequests.ANSWER_TIME - 1;
        assertSame(Reaction.NOTHING, requests.onTime());
        assertEquals(1, requests.nextCheckIn());
        assertFalse(requests.pill());
        now++;
        assertEquals(0, requests.nextCheckIn());
        assertEquals(new Reaction(Step.NOTHING, Outcome.SILENT, Offer.NONE), requests.onTime());
        assertSame(Reaction.NOTHING, requests.onTime());
        assertTrue(requests.pill());
        assertEquals(-1, requests.nextCheckIn());
    }

    @Test
    public void silenceDoesntBringBackARequestThatIsOver() {
        live(A, DATE, ASKS);
        send();
        live(A, DATE + 1, KeyringMark.NONE);
        now += KeyringRequests.ANSWER_TIME;
        assertEquals(Outcome.SILENT, requests.onTime().outcome());
        assertFalse(requests.pill());
    }

    @Test
    public void aLateAnswerIsNoAnswer() {
        live(A, DATE, ASKS);
        send();
        now += KeyringRequests.ANSWER_TIME;
        assertSame(Reaction.NOTHING, live(A, DATE + 1, OK));
        assertEquals(Outcome.SILENT, requests.onTime().outcome());
    }

    @Test
    public void anAnswerCountsUntilTheLastMoment() {
        live(A, DATE, ASKS);
        send();
        now += KeyringRequests.ANSWER_TIME - 1;
        assertEquals(Outcome.ACCEPTED, live(A, DATE + 1, OK).outcome());
    }

    @Test
    public void nothingOpensWhileAnAnswerIsAwaited() {
        account.mode = KeyringMode.AUTOMATIC;
        live(A, DATE, ASKS);
        send();
        assertSame(Reaction.NOTHING, live(B, DATE + 1, ASKS));
        assertFalse(requests.pill());
        assertFalse(requests.canEnter(requests.request()));
    }

    @Test
    public void aFailedSendingBringsThePillBack() {
        live(A, DATE, ASKS);
        requests.sending();
        assertFalse(requests.pill());
        requests.failed();
        assertTrue(requests.pill());
        assertTrue(requests.canEnter(requests.request()));
        assertEquals(-1, requests.nextCheckIn());
    }

    // Typed by hand

    @Test
    public void offersToSaveWhatWasAccepted() {
        account.saved = false;
        live(A, DATE, ASKS);
        KeyringPhrase typed = type("test phrase");
        assertNull(requests.takeOffered());
        assertEquals(new Reaction(Step.NOTHING, Outcome.NONE, Offer.SAVE), live(A, DATE + 1, OK));
        assertSame(typed, requests.takeOffered());
        assertEquals("test phrase", typed.toText());
        assertNull(requests.takeOffered());
        requests.close();
        assertEquals("test phrase", typed.toText());
    }

    @Test
    public void offersToReplaceARejectedPhrase() {
        account.rejected = true;
        live(A, DATE, ASKS);
        KeyringPhrase typed = type("test phrase");
        assertEquals(Offer.REPLACE, live(B, DATE + 1, OK).offer());
        assertSame(typed, requests.takeOffered());
    }

    @Test
    public void offersNothingWhenItMayNot() {
        for (Runnable change : new Runnable[]{() -> account.saved = true, () -> account.offers = false,
                () -> account.paused = true}) {
            account.set(new FakeAccount());
            account.saved = false;
            change.run();
            KeyringRequests fresh = new KeyringRequests(account, () -> now);
            fresh.onMessage(A, DATE, ASKS, true);
            KeyringPhrase typed = KeyringPhrase.of("test phrase");
            fresh.typed(typed);
            assertSame(Reaction.NOTHING, fresh.onMessage(A, DATE + 1, OK, true));
            assertNull(fresh.takeOffered());
            assertWiped(typed);
        }
    }

    @Test
    public void offersNothingWhileKeyringEnters() {
        live(A, DATE, ASKS);
        KeyringPhrase typed = type("test phrase");
        account.saved = false;
        send();
        assertEquals(new Reaction(Step.NOTHING, Outcome.ACCEPTED, Offer.NONE), live(A, DATE + 1, OK));
        assertWiped(typed);
    }

    @Test
    public void aWrongTypedPhraseIsWiped() {
        account.saved = false;
        live(A, DATE, ASKS);
        KeyringPhrase typed = type("test phrase");
        live(A, DATE + 1, ASKS_AGAIN);
        assertWiped(typed);
        assertSame(Reaction.NOTHING, live(A, DATE + 2, OK));
    }

    @Test
    public void aTypedPhraseIsWipedAfterAMinute() {
        account.saved = false;
        live(A, DATE, ASKS);
        KeyringPhrase typed = type("test phrase");
        now += KeyringRequests.ANSWER_TIME;
        assertEquals(KeyringRequests.TYPED_TIME - KeyringRequests.ANSWER_TIME, requests.nextCheckIn());
        now += KeyringRequests.TYPED_TIME - KeyringRequests.ANSWER_TIME - 1;
        requests.onTime();
        assertEquals("test phrase", typed.toText());
        now++;
        assertSame(Reaction.NOTHING, requests.onTime());
        assertWiped(typed);
        assertEquals(-1, requests.nextCheckIn());
    }

    @Test
    public void aPhraseAcceptedAfterAMinuteIsNotOffered() {
        account.saved = false;
        live(A, DATE, ASKS);
        KeyringPhrase typed = type("test phrase");
        now += KeyringRequests.TYPED_TIME;
        assertSame(Reaction.NOTHING, live(A, DATE + 1, OK));
        assertWiped(typed);
    }

    @Test
    public void anOfferThatNobodyTakesIsWipedToo() {
        account.saved = false;
        live(A, DATE, ASKS);
        KeyringPhrase typed = type("test phrase");
        live(A, DATE + 1, OK);
        now += KeyringRequests.TYPED_TIME;
        assertNull(requests.takeOffered());
        assertWiped(typed);
    }

    @Test
    public void typedWhileNobodyAsksIsNotKept() {
        account.saved = false;
        assertWiped(type("test phrase"));
        live(A, DATE, ASKS);
        KeyringPhrase typed = type("test phrase");
        live(A, DATE + 1, KeyringMark.NONE);
        // What is typed next isn't the phrase, and the answer to the first may still come
        assertWiped(type("something else"));
        assertEquals(Offer.SAVE, live(A, DATE + 2, OK).offer());
        assertSame(typed, requests.takeOffered());
    }

    @Test
    public void aSecondTextReplacesTheFirst() {
        account.saved = false;
        live(A, DATE, ASKS);
        KeyringPhrase first = type("first test phrase");
        now += KeyringRequests.TYPED_TIME - 1;
        KeyringPhrase second = type("second test phrase");
        assertWiped(first);
        now += KeyringRequests.TYPED_TIME - 1;
        assertEquals(Offer.SAVE, live(A, DATE + 1, OK).offer());
        assertSame(second, requests.takeOffered());
    }

    @Test
    public void aTextThatIsNoPhraseReplacesTheFirstToo() {
        live(A, DATE, ASKS);
        KeyringPhrase first = type("first test phrase");
        requests.typed(KeyringPhrase.of("  "));
        assertWiped(first);
    }

    @Test
    public void theNearestDeadlineIsNext() {
        live(A, DATE, ASKS);
        type("test phrase");
        now += 40_000;
        send();
        assertEquals(20_000, requests.nextCheckIn());
        now += 20_000;
        assertSame(Reaction.NOTHING, requests.onTime());
        assertEquals(10_000, requests.nextCheckIn());
    }

    // Orders of events that the plan doesn't name

    @Test
    public void oneConfirmationIsForOneSending() {
        live(A, DATE, ASKS);
        // Two prompts of a double tap, both for this request
        int request = requests.request();
        send();
        now += KeyringRequests.ANSWER_TIME;
        assertEquals(Outcome.SILENT, requests.onTime().outcome());
        // The second prompt is confirmed only now
        assertFalse(requests.canEnter(request));
        assertTrue(requests.canEnter(requests.request()));

        request = requests.request();
        requests.sending();
        requests.failed();
        assertFalse(requests.canEnter(request));
        assertTrue(requests.canEnter(requests.request()));
    }

    @Test
    public void aConfirmationDoesntPassToTheRequestAfterARightPhrase() {
        live(A, DATE, ASKS);
        int request = requests.request();
        assertEquals(Step.NOTHING, live(A, DATE + 1, ASKS_NEXT).step());
        assertFalse(requests.canEnter(request));
        assertTrue(requests.canEnter(requests.request()));
    }

    @Test
    public void aLateFailureDoesntFreeTheNextSending() {
        live(A, DATE, ASKS);
        requests.sending();
        // The answer overtakes the connection, and the next screen asks
        assertEquals(new Reaction(Step.NOTHING, Outcome.ACCEPTED, Offer.NONE), live(B, DATE + 1, ASKS_NEXT));
        assertFalse(requests.pill());
        assertFalse(requests.canEnter(requests.request()));
        requests.failed();
        assertTrue(requests.canEnter(requests.request()));
        requests.sending();
        assertFalse(requests.canEnter(requests.request()));
    }

    @Test
    public void nothingIsEnteredAfterATextTypedByHand() {
        account.mode = KeyringMode.AUTOMATIC;
        live(A, DATE, ASKS);
        int request = requests.request();
        type("test phrase");
        // If it was right, the bot no longer waits, and we don't know that yet
        assertFalse(requests.pill());
        assertFalse(requests.canEnter(request));
        assertSame(Reaction.NOTHING, live(B, DATE + 1, ASKS));
        assertFalse(requests.pill());
        live(B, DATE + 2, ASKS_AGAIN);
        assertTrue(requests.pill());

        // Something that is no phrase went to the bot as well
        requests.typed(null);
        assertFalse(requests.pill());
        assertEquals(KeyringRequests.ANSWER_TIME, requests.nextCheckIn());
        now += KeyringRequests.ANSWER_TIME;
        assertSame(Reaction.NOTHING, requests.onTime());
        assertTrue(requests.pill());
        assertEquals(-1, requests.nextCheckIn());
    }

    @Test
    public void aTextTypedByHandDoesntHoldTheNextRequest() {
        live(A, DATE, ASKS);
        type("/start");
        live(A, DATE + 1, KeyringMark.NONE);
        assertEquals(Step.SHEET, live(A, DATE + 5, ASKS).step());
    }

    private Reaction live(int id, int date, KeyringMark mark) {
        return requests.onMessage(id, date, mark, true);
    }

    private Reaction loaded(int id, int date, KeyringMark mark) {
        return requests.onMessage(id, date, mark, false);
    }

    private void send() {
        assertTrue(!account.saved || requests.canEnter(requests.request()));
        requests.sending();
        requests.sent();
    }

    private KeyringPhrase type(String text) {
        KeyringPhrase phrase = KeyringPhrase.of(text);
        requests.typed(phrase);
        return phrase;
    }

    private void assertOver() {
        assertEquals(0, requests.request());
        assertFalse(requests.pill());
        assertFalse(requests.canEnter(0));
    }

    private static void assertWiped(KeyringPhrase phrase) {
        assertThrows(IllegalStateException.class, phrase::bytes);
    }

    private static final class FakeAccount implements KeyringRequests.Account {
        boolean saved = true, rejected, paused, offers = true;
        KeyringMode mode = KeyringMode.ASK;

        void set(FakeAccount other) {
            saved = other.saved;
            rejected = other.rejected;
            paused = other.paused;
            offers = other.offers;
            mode = other.mode;
        }

        @Override
        public boolean saved() {
            return saved;
        }

        @Override
        public boolean rejected() {
            return rejected;
        }

        @Override
        public boolean paused() {
            return paused;
        }

        @Override
        public boolean offers() {
            return offers;
        }

        @Override
        public KeyringMode mode() {
            return mode;
        }
    }
}
