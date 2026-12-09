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
import com.jagrosh.easysql.columns.BooleanColumn;
import com.jagrosh.easysql.columns.IntegerColumn;
import com.jagrosh.easysql.columns.LongColumn;
import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.FixedCache;
import java.sql.ResultSet;
import java.sql.SQLException;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed.Field;
import org.json.JSONObject;

/**
 * サーバーを守るための設定（参加時の検査、ハニーポット、サーバー破壊の検知）の読み書き。どれも既定では無効。
 */
public class ProtectionManager extends DataManager
{
    private final static String DISPLAY_EMOJI = "🚧"; // 🚧
    
    public final static SQLColumn<Long> GUILD_ID = new LongColumn("GUILD_ID", false, 0L, true);
    public final static SQLColumn<Integer> MIN_ACCOUNT_AGE_HOURS = new IntegerColumn("MIN_ACCOUNT_AGE_HOURS", false, 0);
    public final static SQLColumn<Boolean> REQUIRE_AVATAR = new BooleanColumn("REQUIRE_AVATAR", false, false);
    public final static SQLColumn<Long> HONEYPOT_CHANNEL_ID = new LongColumn("HONEYPOT_CHANNEL_ID", false, 0L);
    public final static SQLColumn<Integer> HONEYPOT_STRIKES = new IntegerColumn("HONEYPOT_STRIKES", false, 0);
    public final static SQLColumn<Integer> NUKE_ALERT_ACTIONS = new IntegerColumn("NUKE_ALERT_ACTIONS", false, 0);
    
    private final FixedCache<Long, ProtectionSettings> cache = new FixedCache<>(Constants.DEFAULT_CACHE_SIZE);
    private final ProtectionSettings disabled = new ProtectionSettings(0, false, 0L, 0, 0);
    
    public ProtectionManager(DatabaseConnector connector)
    {
        super(connector, "PROTECTION");
    }
    
    /**
     * @param minAccountAgeHours 参加を認めるアカウントの、作成からの最短の時間。0なら検査しない
     * @param requireAvatar      アイコンを設定していないアカウントの参加を認めないならtrue
     * @param honeypotChannelId  ハニーポットのチャンネル。0なら無し
     * @param honeypotStrikes    ハニーポットに投稿した人に与えるストライク
     * @param nukeAlertActions   1分の間にこの数を超える破壊的な操作をした人がいたら知らせる。0なら知らせない
     */
    public record ProtectionSettings(int minAccountAgeHours, boolean requireAvatar, long honeypotChannelId, int honeypotStrikes, int nukeAlertActions)
    {
        public boolean hasJoinGate()
        {
            return minAccountAgeHours > 0 || requireAvatar;
        }
        
        public boolean hasHoneypot()
        {
            return honeypotChannelId != 0 && honeypotStrikes > 0;
        }
    }
    
    public ProtectionSettings getSettings(Guild guild)
    {
        ProtectionSettings cached = cache.get(guild.getIdLong());
        if(cached != null)
            return cached;
        ProtectionSettings settings = read(selectAll(GUILD_ID.is(guild.getIdLong())), rs -> rs.next() 
                ? new ProtectionSettings(MIN_ACCOUNT_AGE_HOURS.getValue(rs), REQUIRE_AVATAR.getValue(rs), 
                        HONEYPOT_CHANNEL_ID.getValue(rs), HONEYPOT_STRIKES.getValue(rs), NUKE_ALERT_ACTIONS.getValue(rs)) 
                : disabled);
        if(settings == null)
            return disabled;
        cache.put(guild.getIdLong(), settings);
        return settings;
    }
    
    public void setJoinGate(Guild guild, int minAccountAgeHours, boolean requireAvatar)
    {
        update(guild, rs -> 
        {
            MIN_ACCOUNT_AGE_HOURS.updateValue(rs, minAccountAgeHours);
            REQUIRE_AVATAR.updateValue(rs, requireAvatar);
        });
    }
    
    public void setHoneypot(Guild guild, long channelId, int strikes)
    {
        update(guild, rs -> 
        {
            HONEYPOT_CHANNEL_ID.updateValue(rs, channelId);
            HONEYPOT_STRIKES.updateValue(rs, strikes);
        });
    }
    
    public void setNukeAlertActions(Guild guild, int actions)
    {
        update(guild, rs -> NUKE_ALERT_ACTIONS.updateValue(rs, actions));
    }
    
    @FunctionalInterface
    private interface RowChange
    {
        void apply(ResultSet row) throws SQLException;
    }
    
    /**
     * サーバーの行に change を当てて保存する。行が無ければ作る。
     */
    private void update(Guild guild, RowChange change)
    {
        cache.pull(guild.getIdLong());
        readWrite(selectAll(GUILD_ID.is(guild.getIdLong())), rs -> 
        {
            boolean exists = rs.next();
            if(!exists)
            {
                rs.moveToInsertRow();
                GUILD_ID.updateValue(rs, guild.getIdLong());
            }
            change.apply(rs);
            if(exists)
                rs.updateRow();
            else
                rs.insertRow();
        });
    }
    
    /**
     * @return /settings に出す欄。何も有効でなければnull
     */
    public Field getSettingsDisplay(Guild guild, Localizer t)
    {
        ProtectionSettings settings = getSettings(guild);
        StringBuilder lines = new StringBuilder();
        if(settings.minAccountAgeHours() > 0)
            lines.append(t.text("display.protection.accountAge", settings.minAccountAgeHours())).append("\n");
        if(settings.requireAvatar())
            lines.append(t.text("display.protection.requireAvatar")).append("\n");
        if(settings.hasHoneypot())
            lines.append(t.text("display.protection.honeypot", "<#" + settings.honeypotChannelId() + ">", settings.honeypotStrikes())).append("\n");
        if(settings.nukeAlertActions() > 0)
            lines.append(t.text("display.protection.nukeAlert", settings.nukeAlertActions())).append("\n");
        return lines.length() == 0 ? null : new Field(DISPLAY_EMOJI + " " + t.text("display.protection.title"), lines.toString().trim(), true);
    }
    
    public JSONObject getSettingsJson(Guild guild)
    {
        ProtectionSettings settings = getSettings(guild);
        return new JSONObject()
                .put("minAccountAgeHours", settings.minAccountAgeHours())
                .put("requireAvatar", settings.requireAvatar())
                .put("honeypotChannelId", settings.honeypotChannelId())
                .put("honeypotStrikes", settings.honeypotStrikes())
                .put("nukeAlertActions", settings.nukeAlertActions());
    }
}
