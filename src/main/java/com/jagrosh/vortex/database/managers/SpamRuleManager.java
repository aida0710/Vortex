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
package com.jagrosh.vortex.database.managers;

import com.jagrosh.easysql.DataManager;
import com.jagrosh.easysql.DatabaseConnector;
import com.jagrosh.easysql.SQLColumn;
import com.jagrosh.easysql.columns.IntegerColumn;
import com.jagrosh.easysql.columns.LongColumn;
import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.automod.SpamRule;
import com.jagrosh.vortex.config.SpamRuleSetting;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.FixedCache;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed.Field;
import org.json.JSONObject;

/**
 * サーバーごとの、追加の検査（SpamRule）の設定の読み書き。有効な検査だけを行として持つ。
 */
public class SpamRuleManager extends DataManager
{
    private final static String DISPLAY_EMOJI = "📢"; // 📢
    
    public final static SQLColumn<Long> GUILD_ID = new LongColumn("GUILD_ID", false, 0L);
    public final static SQLColumn<Integer> RULE_ID = new IntegerColumn("RULE_ID", false, 0);
    public final static SQLColumn<Integer> LIMIT_VALUE = new IntegerColumn("LIMIT_VALUE", false, 0);
    public final static SQLColumn<Integer> STRIKES = new IntegerColumn("STRIKES", false, 0);
    
    private final FixedCache<Long, Map<SpamRule, SpamRuleSetting>> cache = new FixedCache<>(Constants.DEFAULT_CACHE_SIZE);
    
    public SpamRuleManager(DatabaseConnector connector)
    {
        super(connector, "SPAM_RULES");
    }

    @Override
    protected String primaryKey()
    {
        return GUILD_ID + ", " + RULE_ID;
    }
    
    /**
     * @return 有効な検査と、その設定
     */
    public Map<SpamRule, SpamRuleSetting> getRules(Guild guild)
    {
        Map<SpamRule, SpamRuleSetting> cached = cache.get(guild.getIdLong());
        if(cached != null)
            return cached;
        Map<SpamRule, SpamRuleSetting> rules = read(selectAll(GUILD_ID.is(guild.getIdLong())), rs -> 
        {
            Map<SpamRule, SpamRuleSetting> found = new EnumMap<>(SpamRule.class);
            while(rs.next())
            {
                SpamRule rule = SpamRule.ofId(RULE_ID.getValue(rs));
                if(rule != null)
                    found.put(rule, new SpamRuleSetting(LIMIT_VALUE.getValue(rs), STRIKES.getValue(rs)));
            }
            return found;
        });
        Map<SpamRule, SpamRuleSetting> readOnly = rules == null ? Collections.emptyMap() : Collections.unmodifiableMap(rules);
        cache.put(guild.getIdLong(), readOnly);
        return readOnly;
    }
    
    /**
     * @param setting 無効（ストライクが0）なら、その検査の行を消す
     */
    public void setRule(Guild guild, SpamRule rule, SpamRuleSetting setting)
    {
        cache.pull(guild.getIdLong());
        readWrite(selectAll(GUILD_ID.is(guild.getIdLong()) + " AND " + RULE_ID.is(rule.id)), rs -> 
        {
            boolean exists = rs.next();
            if(!setting.isEnabled())
            {
                if(exists)
                    rs.deleteRow();
                return;
            }
            if(!exists)
            {
                rs.moveToInsertRow();
                GUILD_ID.updateValue(rs, guild.getIdLong());
                RULE_ID.updateValue(rs, rule.id);
            }
            LIMIT_VALUE.updateValue(rs, setting.limit());
            STRIKES.updateValue(rs, setting.strikes());
            if(exists)
                rs.updateRow();
            else
                rs.insertRow();
        });
    }
    
    /**
     * @return /settings に出す欄。有効な検査が無ければnull
     */
    public Field getRulesDisplay(Guild guild, Localizer t)
    {
        Map<SpamRule, SpamRuleSetting> rules = getRules(guild);
        if(rules.isEmpty())
            return null;
        String lines = rules.entrySet().stream()
                .map(rule -> t.text("display.spamRule." + rule.getKey().key, rule.getValue().limit()) 
                        + ": `" + rule.getValue().strikes() + " " + Action.STRIKE.getEmoji() + "`")
                .collect(Collectors.joining("\n"));
        return new Field(DISPLAY_EMOJI + " " + t.text("display.spamRule.title"), lines, true);
    }
    
    public JSONObject getRulesJson(Guild guild)
    {
        JSONObject json = new JSONObject();
        getRules(guild).forEach((rule, setting) -> 
                json.put(rule.key, new JSONObject().put("limit", setting.limit()).put("strikes", setting.strikes())));
        return json;
    }
}
