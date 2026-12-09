/*
 * Copyright 2018 John Grosh (john.a.grosh@gmail.com).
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
import com.jagrosh.easysql.columns.InstantColumn;
import com.jagrosh.easysql.columns.LongColumn;
import net.dv8tion.jda.api.sharding.ShardManager;
import com.jagrosh.vortex.utils.Pair;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.attribute.ISlowmodeChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import org.json.JSONObject;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 *
 * @author Michail K (mysteriouscursor+git@protonmail.com)
 */
public class TempSlowmodeManager extends DataManager
{
    public static final SQLColumn<Long> CHANNEL_ID = new LongColumn("CHANNEL_ID", false, 0, true);
    public static final SQLColumn<Instant> FINISH = new InstantColumn("FINISH", false, Instant.EPOCH);

    public TempSlowmodeManager(DatabaseConnector connector)
    {
        super(connector, "TEMP_SLOWMODES");
    }

    public JSONObject getAllSlowmodesJson(Guild guild)
    {
        JSONObject json = new JSONObject();
        for(GuildChannel channel : guild.getChannels())
        {
            read(selectAll(CHANNEL_ID.is(channel.getId())), rs ->
            {
                if(rs.next())
                    json.put(channel.getId(), FINISH.getValue(rs).getEpochSecond());
            });
        }
        return json;
    }
    
    public void setSlowmode(long channelId, Instant finish)
    {
        readWrite(selectAll(CHANNEL_ID.is(channelId)), rs ->
        {
            if(rs.next())
            {
                FINISH.updateValue(rs, finish);
                rs.updateRow();
            }
            else
            {
                rs.moveToInsertRow();
                CHANNEL_ID.updateValue(rs, channelId);
                FINISH.updateValue(rs, finish);
                rs.insertRow();
            }
        });
    }
    
    public void clearSlowmode(long channelId)
    {
        readWrite(selectAll(CHANNEL_ID.is(channelId)), rs ->
        {
            if(rs.next())
                rs.deleteRow();
        });
    }
    
    /**
     * @return 一時スローモードが解除されるまでの秒数。一時スローモードが無ければ0
     */
    public int timeUntilDisableSlowmode(long channelId)
    {
        return read(selectAll(CHANNEL_ID.is(channelId)), rs ->
        {
            if(rs.next())
                return (int)(Instant.now().until(FINISH.getValue(rs), ChronoUnit.SECONDS));
            return 0;
        });
    }
    
    public void checkSlowmode(ShardManager shards)
    {
        readWrite(selectAll(FINISH.isLessThan(Instant.now().getEpochSecond())), rs -> 
        {
            while(rs.next())
            {
                ISlowmodeChannel channel = shards.getChannelById(ISlowmodeChannel.class, CHANNEL_ID.getValue(rs));
                // チャンネルが見つからないのは、未接続のシャードや一時的な障害でも起きるので、行は消さずに次回また見る
                if(channel==null)
                    continue;
                if(channel.getGuild().getSelfMember().hasPermission(channel, Permission.MANAGE_CHANNEL))
                    channel.getManager().setSlowmode(0).reason("Temporary Slowmode Completed").queue(s->{}, f->{});
                rs.deleteRow();
            }
        });
    }
}
