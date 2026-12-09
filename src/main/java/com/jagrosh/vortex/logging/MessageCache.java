/*
 * Copyright 2018 John Grosh (jagrosh).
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
package com.jagrosh.vortex.logging;

import com.jagrosh.vortex.utils.FixedCache;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.ISnowflake;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Message.Attachment;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.entities.sticker.StickerItem;
import net.dv8tion.jda.api.sharding.ShardManager;

/**
 * 編集・削除のログに元の内容を出すための、サーバーごとのメッセージの控え。
 * イベントは複数のシャードのスレッドから届くので、公開メソッドは同期している。
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class MessageCache
{
    private final static int SIZE = 1000;
    private final HashMap<Long,FixedCache<Long,CachedMessage>> cache = new HashMap<>();
    
    public synchronized CachedMessage putMessage(Message m)
    {
        return cache.computeIfAbsent(m.getGuild().getIdLong(), guildId -> new FixedCache<>(SIZE))
                .put(m.getIdLong(), new CachedMessage(m));
    }
    
    public synchronized CachedMessage pullMessage(Guild guild, long messageId)
    {
        FixedCache<Long,CachedMessage> guildCache = cache.get(guild.getIdLong());
        return guildCache == null ? null : guildCache.pull(messageId);
    }
    
    public synchronized List<CachedMessage> getMessages(Guild guild, Predicate<CachedMessage> predicate)
    {
        FixedCache<Long,CachedMessage> guildCache = cache.get(guild.getIdLong());
        if(guildCache == null)
            return Collections.emptyList();
        return guildCache.getValues().stream().filter(predicate).collect(Collectors.toList());
    }
    
    public class CachedMessage implements ISnowflake
    {
        private final String content, username;
        private final long id, author, channel, guild;
        private final List<Attachment> attachments;
        private final List<String> stickerNames;
        
        private CachedMessage(Message message)
        {
            content = message.getContentRaw();
            id = message.getIdLong();
            author = message.getAuthor().getIdLong();
            username = message.getAuthor().getName();
            channel = message.getChannel().getIdLong();
            guild = message.isFromGuild() ? message.getGuild().getIdLong() : 0L;
            attachments = message.getAttachments();
            stickerNames = message.getStickers().stream().map(StickerItem::getName).collect(Collectors.toList());
        }
        
        public String getContentRaw()
        {
            return content;
        }
        
        public List<Attachment> getAttachments()
        {
            return attachments;
        }
        
        public List<String> getStickerNames()
        {
            return stickerNames;
        }
        
        public User getAuthor(ShardManager shardManager)
        {
            return shardManager.getUserById(author);
        }
        
        public String getUsername()
        {
            return username;
        }
        
        public long getAuthorId()
        {
            return author;
        }
        
        public long getChannelId()
        {
            return channel;
        }
        
        /**
         * @return メッセージがあったチャンネル（テキスト・スレッド・フォーラムの投稿・ボイスチャンネル内チャットなど）。
         *         チャンネルやサーバーが既に無ければnull
         */
        public GuildMessageChannel getChannel(ShardManager shardManager)
        {
            Guild g = getGuild(shardManager);
            return g == null ? null : getChannel(g);
        }
        
        public GuildMessageChannel getChannel(Guild guild)
        {
            return guild.getChannelById(GuildMessageChannel.class, channel);
        }
        
        public Guild getGuild(ShardManager shardManager)
        {
            if (guild == 0L)
                return null;
            return shardManager.getGuildById(guild);
        }

        @Override
        public long getIdLong()
        {
            return id;
        }
    }
}
