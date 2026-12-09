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
import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.utils.FixedCache;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import net.dv8tion.jda.api.entities.Guild;
import org.json.JSONArray;

/**
 * サーバーごとに有効・無効を切り替えるだけの機能の、有効になっているものの読み書き。どれも既定では無効。
 */
public class GuildToggleManager extends DataManager
{
    public enum GuildToggle
    {
        /** 許可されていない人が入れたBotをキックする */
        BOT_GATE("botGate", 1),
        /** サーバー破壊を検知したとき、知らせるだけでなく、その人の危険な権限を外す */
        NUKE_QUARANTINE("nukeQuarantine", 2),
        /** Discordのトークンを含むメッセージを削除する */
        TOKEN_GUARD("tokenGuard", 3);
        
        /** 書き出しとAPIで使う名前 */
        public final String key;
        /** データベースに保存する番号。並べ替えても変わらないよう、順番（ordinal）とは別に持つ */
        public final int id;
        
        GuildToggle(String key, int id)
        {
            this.key = key;
            this.id = id;
        }
    }
    
    public final static SQLColumn<Long> GUILD_ID = new LongColumn("GUILD_ID", false, 0L);
    public final static SQLColumn<Integer> TOGGLE_ID = new IntegerColumn("TOGGLE_ID", false, 0);
    
    private final FixedCache<Long, Set<GuildToggle>> cache = new FixedCache<>(Constants.DEFAULT_CACHE_SIZE);
    
    public GuildToggleManager(DatabaseConnector connector)
    {
        super(connector, "GUILD_TOGGLES");
    }

    @Override
    protected String primaryKey()
    {
        return GUILD_ID + ", " + TOGGLE_ID;
    }
    
    public boolean isEnabled(Guild guild, GuildToggle toggle)
    {
        return getEnabled(guild).contains(toggle);
    }
    
    public Set<GuildToggle> getEnabled(Guild guild)
    {
        Set<GuildToggle> cached = cache.get(guild.getIdLong());
        if(cached != null)
            return cached;
        Set<GuildToggle> enabled = read(selectAll(GUILD_ID.is(guild.getIdLong())), rs -> 
        {
            Set<GuildToggle> found = EnumSet.noneOf(GuildToggle.class);
            while(rs.next())
                for(GuildToggle toggle: GuildToggle.values())
                    if(toggle.id == TOGGLE_ID.getValue(rs))
                        found.add(toggle);
            return found;
        });
        Set<GuildToggle> readOnly = enabled == null ? Collections.emptySet() : Collections.unmodifiableSet(enabled);
        cache.put(guild.getIdLong(), readOnly);
        return readOnly;
    }
    
    public void setEnabled(Guild guild, GuildToggle toggle, boolean enabled)
    {
        cache.pull(guild.getIdLong());
        readWrite(selectAll(GUILD_ID.is(guild.getIdLong()) + " AND " + TOGGLE_ID.is(toggle.id)), rs -> 
        {
            boolean exists = rs.next();
            if(exists && !enabled)
                rs.deleteRow();
            if(!exists && enabled)
            {
                rs.moveToInsertRow();
                GUILD_ID.updateValue(rs, guild.getIdLong());
                TOGGLE_ID.updateValue(rs, toggle.id);
                rs.insertRow();
            }
        });
    }
    
    public JSONArray getEnabledJson(Guild guild)
    {
        JSONArray json = new JSONArray();
        getEnabled(guild).forEach(toggle -> json.put(toggle.key));
        return json;
    }
}
