/*
 * Copyright 2018 John Grosh (jagrosh).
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

import com.jagrosh.vortex.automod.SpamRule;
import com.jagrosh.vortex.config.SpamRuleSetting;
import com.jagrosh.vortex.database.Database;
import com.jagrosh.vortex.database.managers.GuildToggleManager.GuildToggle;
import com.jagrosh.vortex.database.managers.ProtectionManager.ProtectionSettings;
import java.lang.reflect.Proxy;
import java.util.List;
import net.dv8tion.jda.api.entities.Guild;
import org.junit.Test;
import static org.junit.Assert.*;

public class DatabaseTest
{
    @Test
    public void allTablesAreCreatedOnEmptyDatabase() throws Exception
    {
        Database database = new Database("mem:vortex-test", "sa", "");
        assertFalse(database.getConnection().isClosed());
        database.shutdown();
    }
    
    @Test
    public void spamRulesAreSavedChangedAndRemoved() throws Exception
    {
        Database database = new Database("mem:vortex-spam-rules", "sa", "");
        Guild guild = guildWithId(1234L);
        assertTrue(database.spamRules.getRules(guild).isEmpty());
        
        database.spamRules.setRule(guild, SpamRule.EMOJIS, new SpamRuleSetting(10, 2));
        database.spamRules.setRule(guild, SpamRule.LINKS, new SpamRuleSetting(0, 1));
        assertEquals(new SpamRuleSetting(10, 2), database.spamRules.getRules(guild).get(SpamRule.EMOJIS));
        assertEquals(2, database.spamRules.getRules(guild).size());
        
        database.spamRules.setRule(guild, SpamRule.EMOJIS, new SpamRuleSetting(20, 3));
        assertEquals(new SpamRuleSetting(20, 3), database.spamRules.getRules(guild).get(SpamRule.EMOJIS));
        
        database.spamRules.setRule(guild, SpamRule.EMOJIS, SpamRuleSetting.DISABLED);
        assertFalse(database.spamRules.getRules(guild).containsKey(SpamRule.EMOJIS));
        assertTrue(database.spamRules.getRules(guildWithId(5678L)).isEmpty());
        database.shutdown();
    }
    
    @Test
    public void protectionSettingsKeepTheValuesOfOtherFeatures() throws Exception
    {
        Database database = new Database("mem:vortex-protection", "sa", "");
        Guild guild = guildWithId(1234L);
        assertFalse(database.protection.getSettings(guild).hasJoinGate());
        
        database.protection.setJoinGate(guild, 24, true);
        database.protection.setHoneypot(guild, 99L, 3);
        database.protection.setNukeAlertActions(guild, 10);
        assertEquals(new ProtectionSettings(24, true, 99L, 3, 10), database.protection.getSettings(guild));
        
        database.protection.setHoneypot(guild, 0L, 0);
        assertEquals(new ProtectionSettings(24, true, 0L, 0, 10), database.protection.getSettings(guild));
        database.shutdown();
    }
    
    @Test
    public void togglesAreOffUntilEnabledAndCanBeTurnedOffAgain() throws Exception
    {
        Database database = new Database("mem:vortex-toggles", "sa", "");
        Guild guild = guildWithId(1234L);
        assertFalse(database.toggles.isEnabled(guild, GuildToggle.BOT_GATE));
        
        database.toggles.setEnabled(guild, GuildToggle.BOT_GATE, true);
        database.toggles.setEnabled(guild, GuildToggle.BOT_GATE, true);
        assertTrue(database.toggles.isEnabled(guild, GuildToggle.BOT_GATE));
        assertFalse(database.toggles.isEnabled(guild, GuildToggle.NUKE_QUARANTINE));
        
        database.toggles.setEnabled(guild, GuildToggle.BOT_GATE, false);
        assertFalse(database.toggles.isEnabled(guild, GuildToggle.BOT_GATE));
        database.shutdown();
    }
    
    @Test
    public void verificationRecordsFindOtherUsersAndExpire() throws Exception
    {
        Database database = new Database("mem:vortex-verifications", "sa", "");
        String address = "a".repeat(64), device = "b".repeat(64), otherDevice = "c".repeat(64);
        database.verificationRecords.save(1L, 100L, address, device, 1000L);
        database.verificationRecords.save(1L, 200L, address, otherDevice, 2000L);
        database.verificationRecords.save(1L, 300L, null, otherDevice, 3000L);
        
        assertEquals(List.of(200L), database.verificationRecords.otherUsersWithAddress(1L, 100L, address));
        assertEquals(List.of(), database.verificationRecords.otherUsersWithDevice(1L, 100L, device));
        assertEquals(List.of(300L), database.verificationRecords.otherUsersWithDevice(1L, 200L, otherDevice));
        // 別のサーバーの記録、アドレスを記録しなかった人、形のおかしいハッシュとは一致しない
        assertEquals(List.of(), database.verificationRecords.otherUsersWithAddress(2L, 100L, address));
        assertEquals(List.of(), database.verificationRecords.otherUsersWithAddress(1L, 100L, null));
        assertEquals(List.of(), database.verificationRecords.otherUsersWithAddress(1L, 100L, "' OR '1'='1"));
        
        database.verificationRecords.deleteOlderThan(2500L);
        assertEquals(List.of(), database.verificationRecords.otherUsersWithAddress(1L, 100L, address));
        assertEquals(List.of(300L), database.verificationRecords.otherUsersWithDevice(1L, 999L, otherDevice));
        database.shutdown();
    }
    
    /**
     * @return IDだけを答えるサーバー（データベースの読み書きは、サーバーのIDしか使わない）
     */
    private static Guild guildWithId(long id)
    {
        return (Guild) Proxy.newProxyInstance(Guild.class.getClassLoader(), new Class<?>[]{Guild.class}, (proxy, method, args) -> 
        {
            if(method.getName().equals("getIdLong"))
                return id;
            if(method.getName().equals("getId"))
                return Long.toString(id);
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
