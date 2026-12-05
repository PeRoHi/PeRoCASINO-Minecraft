package me.bokan.perocasino.data;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerDataStoreTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    @TempDir
    Path temp;

    private PlayerDataStore store() {
        return new PlayerDataStore(temp, Logger.getLogger("test"));
    }

    @Test
    void roundTrip() {
        PlayerDataStore store = store();
        PlayerData data = new PlayerData(ID);
        data.setWalletBalance(40);
        data.setDebt(7);
        data.setLoanDeadlineMillis(111L);
        data.setNextInterestMillis(222L);
        assertTrue(store.save(data));

        PlayerDataStore.Result loaded = store.load(ID);
        assertEquals(PlayerDataStore.Outcome.OK, loaded.outcome());
        assertEquals(40, loaded.data().getWalletBalance());
        assertEquals(7, loaded.data().getDebt());
        assertEquals(111L, loaded.data().getLoanDeadlineMillis());
        assertEquals(222L, loaded.data().getNextInterestMillis());
    }

    @Test
    void missingIsNotEmptyLibrary() {
        PlayerDataStore.Result loaded = store().load(ID);
        assertEquals(PlayerDataStore.Outcome.MISSING, loaded.outcome());
        assertNull(loaded.data());
    }

    @Test
    void corruptAndEmptyExistingAreFailed() throws Exception {
        PlayerDataStore store = store();
        Path file = store.fileFor(ID);
        Files.writeString(file, "not: yaml: broken\n");
        PlayerDataStore.Result corrupt = store.load(ID);
        assertEquals(PlayerDataStore.Outcome.FAILED, corrupt.outcome());

        Files.writeString(file, "");
        PlayerDataStore.Result empty = store.load(ID);
        assertEquals(PlayerDataStore.Outcome.FAILED, empty.outcome());
        assertEquals("empty file", empty.reason());
    }

    @Test
    void skipZeroStateWhenNoFile() {
        PlayerDataStore store = store();
        PlayerData data = new PlayerData(ID);
        assertTrue(store.save(data));
        assertFalse(Files.exists(store.fileFor(ID)));
    }

    @Test
    void danglingSymlinkIsFailedNotMissing() throws Exception {
        PlayerDataStore store = store();
        Path file = store.fileFor(ID);
        try {
            Files.createSymbolicLink(file, temp.resolve("does-not-exist.yml"));
        } catch (UnsupportedOperationException | IOException skipped) {
            return;
        }
        PlayerDataStore.Result loaded = store.load(ID);
        assertEquals(PlayerDataStore.Outcome.FAILED, loaded.outcome());
        assertTrue(store.fileExists(ID));
    }

    @Test
    void whitespaceOnlyFileIsFailed() throws Exception {
        PlayerDataStore store = store();
        Path file = store.fileFor(ID);
        Files.writeString(file, " \n\t\n");
        PlayerDataStore.Result loaded = store.load(ID);
        assertEquals(PlayerDataStore.Outcome.FAILED, loaded.outcome());
        assertEquals(" \n\t\n", Files.readString(file));
    }

    @Test
    void saveRefusesOverwriteWhenExistingIsCorrupt() throws Exception {
        PlayerDataStore store = store();
        Path file = store.fileFor(ID);
        Files.writeString(file, "wallet: nope\ndebt: 1\n");
        PlayerData data = new PlayerData(ID);
        data.setWalletBalance(9);
        assertFalse(store.save(data));
        assertEquals("wallet: nope\ndebt: 1\n", Files.readString(file));
    }

    @Test
    void parseRejectsMissingWallet() {
        try {
            PlayerDataYaml.parse(ID, "debt: 1\n");
        } catch (IllegalArgumentException ex) {
            assertTrue(ex.getMessage().contains("wallet"));
            return;
        }
        throw new AssertionError("expected parse failure");
    }

    @Test
    void absentDirectoryIsEmptyOkNotFailed() {
        Path missing = temp.resolve("no-such-players");
        PlayerDataStore store = new PlayerDataStore(missing, Logger.getLogger("test"));
        PlayerDataStore.ListResult listed = store.listPlayerIds();
        assertEquals(PlayerDataStore.ListOutcome.ABSENT, listed.outcome());
        assertTrue(listed.ids().isEmpty());
    }

    @Test
    void listPlayerIdsOnRegularDirReturnsOk() throws Exception {
        PlayerDataStore store = store();
        Path file = store.fileFor(ID);
        Files.writeString(file, "wallet: 1\ndebt: 0\n");
        PlayerDataStore.ListResult listed = store.listPlayerIds();
        assertEquals(PlayerDataStore.ListOutcome.OK, listed.outcome());
        assertTrue(listed.ids().contains(ID));
    }
}
