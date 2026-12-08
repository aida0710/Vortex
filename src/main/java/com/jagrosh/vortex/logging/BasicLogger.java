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
package com.jagrosh.vortex.logging;

import com.jagrosh.vortex.Emoji;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.logging.MessageCache.CachedMessage;
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.LogUtil;
import com.jagrosh.vortex.utils.Usage;
import com.typesafe.config.Config;
import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.PermissionOverride;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;
import net.dv8tion.jda.api.events.user.update.UserUpdateAvatarEvent;
import net.dv8tion.jda.api.events.user.update.UserUpdateGlobalNameEvent;
import net.dv8tion.jda.api.events.user.update.UserUpdateNameEvent;
import net.dv8tion.jda.api.exceptions.PermissionException;
import net.dv8tion.jda.api.utils.FileUpload;
import net.dv8tion.jda.api.utils.ImageFormat;

/**
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class BasicLogger
{
    private final static String EDIT = "\u26A0"; // ⚠
    private final static String DELETE = "\u274C"; // ❌
    private final static String BULK_DELETE = "\uD83D\uDEAE"; // 🚮
    private final static String REDIRECT = "\uD83D\uDD00"; // 🔀
    private final static String REDIR_MID = "\uD83D\uDD39"; // 🔹
    private final static String REDIR_END = "\uD83D\uDD37"; // 🔷
    private final static String NAME = "\uD83D\uDCDB"; // 📛
    private final static String JOIN = "\uD83D\uDCE5"; // 📥
    private final static String NEW = "\uD83C\uDD95"; // 🆕
    private final static String LEAVE = "\uD83D\uDCE4"; // 📤
    private final static String AVATAR = "\uD83D\uDDBC"; // 🖼
    
    // 作成からこの秒数以内のアカウントの参加には「NEW」を付ける
    private final static int NEW_ACCOUNT_SECONDS = 16*60;
    // 編集ログの説明欄に「From」と「To」を並べられる長さ。超えたら「To」をフィールドへ分ける
    private final static int EDIT_DESCRIPTION_LIMIT = 2048;
    
    private final Vortex vortex;
    private final AvatarSaver avatarSaver;
    private final Usage usage = new Usage();
    
    public BasicLogger(Vortex vortex, Config config)
    {
        this.vortex = vortex;
        this.avatarSaver = new AvatarSaver(config);
    }
    
    public Usage getUsage()
    {
        return usage;
    }
    
    private void log(OffsetDateTime now, TextChannel tc, String emote, String message, MessageEmbed embed)
    {
        try
        {
            usage.increment(tc.getGuild().getIdLong());
            var action = tc.sendMessage(logLine(now, tc, emote, message));
            if(embed!=null)
                action.setEmbeds(embed);
            action.queue();
        }
        catch(PermissionException ignore) {}
    }
    
    private void logFile(OffsetDateTime now, TextChannel tc, String emote, String message, byte[] file, String filename)
    {
        try
        {
            usage.increment(tc.getGuild().getIdLong());
            tc.sendMessage(logLine(now, tc, emote, message)).addFiles(FileUpload.fromData(file, filename)).queue();
        }
        catch(PermissionException ignore) {}
    }
    
    private String logLine(OffsetDateTime now, TextChannel tc, String emote, String message)
    {
        return FormatUtil.filterEveryone(LogUtil.basiclogFormat(now, vortex.getDatabase().settings.getSettings(tc.getGuild()).getTimezone(), emote, message));
    }
    
    /**
     * サーバーの管理者は、チャンネルでBotの「メッセージ履歴を読む」を拒否すると、そのチャンネルをメッセージログの対象から外せる。
     * スレッドとフォーラムの投稿は自分の権限設定を持たないので、親チャンネルの設定を見る。
     */
    private static boolean isMessageLogDisabled(GuildMessageChannel channel)
    {
        PermissionOverride override = channel.getPermissionContainer().getPermissionOverride(channel.getGuild().getSelfMember());
        return override!=null && override.getDenied().contains(Permission.MESSAGE_HISTORY);
    }
    
    // Message Logs
    
    public void logMessageEdit(Message newMessage, CachedMessage oldMessage)
    {
        if(oldMessage==null)
            return;
        GuildMessageChannel source = newMessage.getGuildChannel();
        if(isMessageLogDisabled(source))
            return;
        TextChannel tc = vortex.getDatabase().settings.getSettings(newMessage.getGuild()).getMessageLogChannel(newMessage.getGuild());
        if(tc==null)
            return;
        if(newMessage.getContentRaw().equals(oldMessage.getContentRaw()))
            return;
        EmbedBuilder edit = new EmbedBuilder()
                .setColor(Color.YELLOW)
                .appendDescription("**From:** ")
                .appendDescription(FormatUtil.formatMessage(oldMessage));
        String newm = FormatUtil.formatMessage(newMessage);
        if(edit.getDescriptionBuilder().length()+9+newm.length()>EDIT_DESCRIPTION_LIMIT)
            edit.addField("To:", newm.length()>MessageEmbed.VALUE_MAX_LENGTH ? newm.substring(0,MessageEmbed.VALUE_MAX_LENGTH-8)+" (...)" : newm, false);
        else
            edit.appendDescription("\n**To:** "+newm);
        log(newMessage.getTimeEdited()==null ? newMessage.getTimeCreated(): newMessage.getTimeEdited(), tc, EDIT, 
                FormatUtil.formatFullUser(newMessage.getAuthor())+" edited a message in "+source.getAsMention()+":", edit.build());
    }
    
    public void logMessageDelete(CachedMessage oldMessage)
    {
        if(oldMessage==null)
            return;
        Guild guild = oldMessage.getGuild(vortex.getShardManager());
        if(guild==null)
            return;
        GuildMessageChannel source = oldMessage.getChannel(guild);
        if(source==null || isMessageLogDisabled(source))
            return;
        TextChannel tc = vortex.getDatabase().settings.getSettings(guild).getMessageLogChannel(guild);
        if(tc==null)
            return;
        logSingleDelete(tc, source, oldMessage);
    }
    
    private void logSingleDelete(TextChannel tc, GuildMessageChannel source, CachedMessage deleted)
    {
        String formatted = FormatUtil.formatMessage(deleted);
        if(formatted.isEmpty())
            return;
        EmbedBuilder delete = new EmbedBuilder()
                .setColor(Color.RED)
                .appendDescription(formatted);
        User author = deleted.getAuthor(vortex.getShardManager());
        String user = author==null ? FormatUtil.formatCachedMessageFullUser(deleted) : FormatUtil.formatFullUser(author);
        log(OffsetDateTime.now(), tc, DELETE, user+"'s message has been deleted from "+source.getAsMention()+":", delete.build());
    }
    
    public void logMessageBulkDelete(List<CachedMessage> messages, int count, GuildMessageChannel source)
    {
        if(count==0 || messages.isEmpty())
            return;
        TextChannel tc = vortex.getDatabase().settings.getSettings(source.getGuild()).getMessageLogChannel(source.getGuild());
        if(tc==null || isMessageLogDisabled(source))
            return;
        if(messages.size()==1)
        {
            logSingleDelete(tc, source, messages.get(0));
            return;
        }
        byte[] deletedText = LogUtil.logCachedMessagesForwards("Deleted Messages", messages, vortex.getShardManager()).getBytes(StandardCharsets.UTF_8);
        logFile(OffsetDateTime.now(), tc, BULK_DELETE, "**"+count+"** messages were deleted from "+source.getAsMention()
                +" (**"+messages.size()+"** logged):", deletedText, "DeletedMessages.txt");
    }
    
    public void logRedirectPath(Message message, String link, List<String> redirects)
    {
        TextChannel tc = vortex.getDatabase().settings.getSettings(message.getGuild()).getMessageLogChannel(message.getGuild());
        if(tc==null)
            return;
        StringBuilder sb = new StringBuilder(REDIR_END+" **"+link+"**");
        for(int i=0; i<redirects.size(); i++)
            sb.append("\n").append(redirects.size()-1==i ? REDIR_END + " **" : REDIR_MID).append(redirects.get(i)).append(redirects.size()-1==i ? "**" : "");
        log(OffsetDateTime.now(), tc, REDIRECT, 
                FormatUtil.formatFullUser(message.getAuthor())+"'s message in "+message.getGuildChannel().getAsMention()+" contained redirects:", 
                new EmbedBuilder().setColor(Color.BLUE.brighter().brighter()).appendDescription(sb.toString()).build());
    }
    
    
    // Server Logs
    
    public void logNameChange(UserUpdateNameEvent event)
    {
        logToServerLogsOf(event.getUser(), FormatUtil.formatName(event.getOldName())+" (ID:"
                +event.getUser().getId()+") has changed names to "+FormatUtil.formatUser(event.getUser()));
    }
    
    public void logGlobalNameChange(UserUpdateGlobalNameEvent event)
    {
        logToServerLogsOf(event.getUser(), FormatUtil.formatFullUser(event.getUser())+" has changed display names from "
                +displayName(event.getOldGlobalName())+" to "+displayName(event.getNewGlobalName()));
    }
    
    private static String displayName(String globalName)
    {
        return globalName==null ? "_none_" : FormatUtil.formatName(globalName);
    }
    
    /**
     * 名前の変更はサーバーに属さないイベントなので、そのユーザーがいるサーバーすべてのサーバーログに出す。
     */
    private void logToServerLogsOf(User user, String message)
    {
        OffsetDateTime now = OffsetDateTime.now();
        user.getMutualGuilds().stream()
            .map(guild -> vortex.getDatabase().settings.getSettings(guild).getServerLogChannel(guild))
            .filter(tc -> tc!=null)
            .forEachOrdered(tc -> log(now, tc, NAME, message, null));
    }
    
    public void logGuildJoin(GuildMemberJoinEvent event)
    {
        TextChannel tc = vortex.getDatabase().settings.getSettings(event.getGuild()).getServerLogChannel(event.getGuild());
        if(tc==null)
            return;
        OffsetDateTime now = OffsetDateTime.now();
        long seconds = event.getUser().getTimeCreated().until(now, ChronoUnit.SECONDS);
        log(now, tc, JOIN, FormatUtil.formatFullUser(event.getUser())+" joined the server. "
                +(seconds<NEW_ACCOUNT_SECONDS ? NEW : "")
                +"\nCreation: "+event.getUser().getTimeCreated().format(DateTimeFormatter.RFC_1123_DATE_TIME)+" ("+FormatUtil.secondsToTimeCompact(seconds)+" ago)", null);
    }
    
    public void logGuildLeave(GuildMemberRemoveEvent event)
    {
        TextChannel tc = vortex.getDatabase().settings.getSettings(event.getGuild()).getServerLogChannel(event.getGuild());
        if(tc==null)
            return;
        OffsetDateTime now = OffsetDateTime.now();
        String msg = FormatUtil.formatFullUser(event.getUser())+" left or was kicked from the server.";
        Member member = event.getMember();
        if(member != null)
        {
            long seconds = member.getTimeJoined().until(now, ChronoUnit.SECONDS);
            String roles = member.getRoles().isEmpty() ? "" 
                    : "\nRoles: `"+member.getRoles().stream().map(role -> role.getName()).collect(Collectors.joining("`, `"))+"`";
            msg += "\nJoined: " + member.getTimeJoined().format(DateTimeFormatter.RFC_1123_DATE_TIME) 
                    + " (" + FormatUtil.secondsToTimeCompact(seconds) + " ago)" + roles;
        }
        log(now, tc, LEAVE, msg, null);
    }
    
    
    // Voice Logs
    
    public void logVoiceUpdate(GuildVoiceUpdateEvent event)
    {
        TextChannel tc = vortex.getDatabase().settings.getSettings(event.getGuild()).getVoiceLogChannel(event.getGuild());
        if(tc==null)
            return;
        String user = FormatUtil.formatFullUser(event.getMember().getUser());
        AudioChannel left = event.getChannelLeft();
        AudioChannel joined = event.getChannelJoined();
        if(left==null)
            log(OffsetDateTime.now(), tc, Emoji.VOICE_JOIN, user+" has joined voice channel _"+joined.getName()+"_", null);
        else if(joined==null)
            log(OffsetDateTime.now(), tc, Emoji.VOICE_LEAVE, user+" has left voice channel _"+left.getName()+"_", null);
        else
            log(OffsetDateTime.now(), tc, Emoji.VOICE_CHANGE, user+" has moved voice channels from _"+left.getName()+"_ to _"+joined.getName()+"_", null);
    }
    
    
    // Avatar Logs
    
    public void logAvatarChange(UserUpdateAvatarEvent event)
    {
        List<TextChannel> logs = event.getUser().getMutualGuilds().stream()
            .map(guild -> vortex.getDatabase().settings.getSettings(guild).getAvatarLogChannel(guild))
            .filter(tc -> tc!=null)
            .collect(Collectors.toList());
        if(logs.isEmpty())
            return;
        OffsetDateTime now = OffsetDateTime.now();
        vortex.getThreadpool().execute(() -> 
        {
            byte[] im = avatarSaver.makeAvatarImage(event.getUser(), event.getOldAvatarUrl(ImageFormat.PNG), event.getOldAvatarId());
            if(im!=null)
                logs.forEach(tc -> logFile(now, tc, AVATAR, FormatUtil.formatFullUser(event.getUser())+" has changed avatars"
                        +(event.getUser().getAvatarId()!=null && event.getUser().getAvatarId().startsWith("a_") ? " " + Emoji.GIF_AVATAR : "")
                        +":", im, "AvatarChange.png"));
        });
    }
}
