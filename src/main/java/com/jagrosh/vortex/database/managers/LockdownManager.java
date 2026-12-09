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
import com.jagrosh.easysql.columns.LongColumn;
import com.jagrosh.vortex.moderation.LockdownPermissions;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;

/**
 * ロックダウン中のチャンネルと、解除のときに戻す、ロックダウン前の権限の記録。
 */
public class LockdownManager extends DataManager
{
    public final static SQLColumn<Long> GUILD_ID = new LongColumn("GUILD_ID", false, 0L);
    public final static SQLColumn<Long> CHANNEL_ID = new LongColumn("CHANNEL_ID", false, 0L, true);
    public final static SQLColumn<Long> ALLOWED_BEFORE = new LongColumn("ALLOWED_BEFORE", false, 0L);
    public final static SQLColumn<Long> DENIED_BEFORE = new LongColumn("DENIED_BEFORE", false, 0L);
    
    public LockdownManager(DatabaseConnector connector)
    {
        super(connector, "LOCKDOWNS");
    }
    
    /**
     * @return ロックダウン中なら、その前の権限。ロックダウン中でなければnull
     */
    public LockdownPermissions getLockdown(GuildChannel channel)
    {
        return read(selectAll(CHANNEL_ID.is(channel.getIdLong())), rs -> 
                rs.next() ? new LockdownPermissions(ALLOWED_BEFORE.getValue(rs), DENIED_BEFORE.getValue(rs)) : null);
    }
    
    public void saveLockdown(GuildChannel channel, LockdownPermissions before)
    {
        readWrite(selectAll(CHANNEL_ID.is(channel.getIdLong())), rs -> 
        {
            // 既にロックダウン中なら、最初に覚えた「前の状態」を上書きしない（今の状態は、ロックダウンで拒否にしたあとの状態）
            if(rs.next())
                return;
            rs.moveToInsertRow();
            GUILD_ID.updateValue(rs, channel.getGuild().getIdLong());
            CHANNEL_ID.updateValue(rs, channel.getIdLong());
            ALLOWED_BEFORE.updateValue(rs, before.allowedBefore());
            DENIED_BEFORE.updateValue(rs, before.deniedBefore());
            rs.insertRow();
        });
    }
    
    public void removeLockdown(GuildChannel channel)
    {
        readWrite(selectAll(CHANNEL_ID.is(channel.getIdLong())), rs -> 
        {
            if(rs.next())
                rs.deleteRow();
        });
    }
}
