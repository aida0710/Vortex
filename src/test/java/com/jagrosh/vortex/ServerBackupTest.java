/*
 * Copyright 2026 Masaki Aida.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jagrosh.vortex;

import com.jagrosh.vortex.backup.BackupDiff;
import com.jagrosh.vortex.backup.BackupDiff.Existing;
import com.jagrosh.vortex.backup.BackupStore;
import com.jagrosh.vortex.backup.ServerBackup;
import com.jagrosh.vortex.backup.ServerBackup.ChannelBackup;
import com.jagrosh.vortex.backup.ServerBackup.OverrideBackup;
import com.jagrosh.vortex.backup.ServerBackup.RoleBackup;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ServerBackupTest
{
    private final static RoleBackup MODERATOR = new RoleBackup(11L, "Moderator", 0xFF0000, 8L, true, false, 2);
    private final static RoleBackup MEMBER = new RoleBackup(12L, "Member", 0, 0L, false, true, 1);
    private final static ChannelBackup CATEGORY = new ChannelBackup(21L, "雑談", "CATEGORY", 0L, 0, "", false, 0, 0, 0, List.of());
    private final static ChannelBackup GENERAL = new ChannelBackup(22L, "general", "TEXT", 21L, 0, "ようこそ", false, 5, 0, 0, 
            List.of(new OverrideBackup(12L, true, 1024L, 2048L)));
    private final static ChannelBackup VOICE = new ChannelBackup(23L, "general", "VOICE", 21L, 1, "", false, 0, 64000, 10, List.of());
    private final static ServerBackup BACKUP = new ServerBackup(1000L, List.of(MODERATOR, MEMBER), List.of(GENERAL, VOICE, CATEGORY));
    
    @Test
    public void aBackupSurvivesBeingWrittenAndReadAsJson()
    {
        assertEquals(BACKUP, ServerBackup.fromJson(new JSONObject(BACKUP.toJson().toString())));
    }
    
    @Test
    public void onlyWhatIsGoneIsRestoredAndCategoriesComeFirst()
    {
        BackupDiff nothingLeft = BackupDiff.missingFrom(BACKUP, Set.of(), Set.of());
        assertEquals(List.of(MEMBER, MODERATOR), nothingLeft.roles());
        assertEquals(List.of(CATEGORY, GENERAL, VOICE), nothingLeft.channels());
        
        BackupDiff nothingGone = BackupDiff.missingFrom(BACKUP, 
                Set.of(new Existing(11L, "Mods (renamed)", ""), new Existing(12L, "Member", "")), 
                Set.of(new Existing(21L, "雑談", "CATEGORY"), new Existing(22L, "general", "TEXT"), new Existing(23L, "general", "VOICE")));
        assertTrue(nothingGone.isEmpty());
    }
    
    @Test
    public void somethingRestoredEarlierUnderANewIdIsNotCreatedTwice()
    {
        BackupDiff afterRestore = BackupDiff.missingFrom(BACKUP, 
                Set.of(new Existing(911L, "Moderator", ""), new Existing(912L, "Member", "")), 
                Set.of(new Existing(921L, "雑談", "CATEGORY"), new Existing(922L, "general", "TEXT")));
        assertTrue(afterRestore.roles().isEmpty());
        // 同じ名前でも、種類が違うチャンネル（テキストとボイス）は別のもの
        assertEquals(List.of(VOICE), afterRestore.channels());
    }
    
    @Test
    public void onlyTheNewestBackupsAreKept() throws Exception
    {
        Path directory = Files.createTempDirectory("vortex-backups");
        BackupStore store = new BackupStore(directory);
        for(int created = 1; created <= BackupStore.MAX_BACKUPS_PER_GUILD + 2; created++)
            store.save(1L, new ServerBackup(created, List.of(), List.of()));
        List<ServerBackup> kept = store.list(1L);
        assertEquals(BackupStore.MAX_BACKUPS_PER_GUILD, kept.size());
        assertEquals(BackupStore.MAX_BACKUPS_PER_GUILD + 2, kept.get(0).createdEpochSeconds());
        assertEquals(3, kept.get(kept.size() - 1).createdEpochSeconds());
        assertTrue(store.list(2L).isEmpty());
    }
    
    @Test
    public void aNewBackupIsNotAllowedRightAfterTheLastOne() throws Exception
    {
        BackupStore store = new BackupStore(Files.createTempDirectory("vortex-backups"));
        assertTrue(store.untilNextAllowed(1L, 5000L).isZero());
        store.save(1L, new ServerBackup(5000L, List.of(), List.of()));
        assertEquals(BackupStore.MIN_INTERVAL.minusSeconds(60), store.untilNextAllowed(1L, 5060L));
        assertTrue(store.untilNextAllowed(1L, 5000L + BackupStore.MIN_INTERVAL.toSeconds()).isZero());
        assertTrue(store.untilNextAllowed(2L, 5060L).isZero());
    }
}
