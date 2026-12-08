/*
 * Copyright 2018 John Grosh (john.a.grosh@gmail.com).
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
package com.jagrosh.vortex.utils;

import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.logging.MessageCache.CachedMessage;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.sharding.ShardManager;

/**
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class LogUtil
{
    // Constants
    private final static String NO_REASON = "[no reason specified]";
    
    // Channel logging formats
    private final static String LOG_TIME = "`[%s]`";
    private final static String MODLOG_CASE = " `[%d]`";
    private final static String EMOJI = " %s";
    private final static String ACTION = " %s";
    private final static String MODERATOR = " %s";
    private final static String TARGET_USER = " %s";
    private final static String REASON = "\n`[ Reason ]` %s";
    
    private final static String MODLOG_USER_FORMAT   = LOG_TIME + MODLOG_CASE + EMOJI + MODERATOR + ACTION + TARGET_USER + REASON;
    private final static String MODLOG_TIME_FORMAT   = LOG_TIME + MODLOG_CASE + EMOJI + MODERATOR + ACTION + TARGET_USER + " for %s" + REASON;
    private final static String MODLOG_CLEAN_FORMAT  = LOG_TIME + MODLOG_CASE + EMOJI + MODERATOR + ACTION + " `%d` messages in %s\n`[Criteria]` %s" + REASON;
    private final static String MODLOG_STRIKE_FORMAT = LOG_TIME + MODLOG_CASE + EMOJI + MODERATOR + " gave `%d` strikes `[%d → %d]` to" + TARGET_USER + REASON;
    private final static String MODLOG_PARDON_FORMAT = LOG_TIME + MODLOG_CASE + EMOJI + MODERATOR + " pardoned `%d` strikes `[%d → %d]` from" + TARGET_USER + REASON;
    private final static String MODLOG_RAID_FORMAT   = LOG_TIME + MODLOG_CASE + EMOJI + MODERATOR + " `%s` anti-raid mode" + REASON;
    
    private final static String BASICLOG_FORMAT = LOG_TIME + EMOJI + " %s";
    
    // Modlog methods
    public static String modlogUserFormat(OffsetDateTime time, ZoneId zone, int caseNum, User moderator, Action action, User target, String reason)
    {
        return String.format(MODLOG_USER_FORMAT, timeF(time, zone), caseNum, action.getEmoji(), FormatUtil.formatUser(moderator), 
                action.getVerb(), FormatUtil.formatFullUser(target), 
                reasonF(reason));
    }
    
    public static String modlogTimeFormat(OffsetDateTime time, ZoneId zone, int caseNum, User moderator, Action action, long minutes, User target, String reason)
    {
        return String.format(MODLOG_TIME_FORMAT, timeF(time, zone), caseNum, action.getEmoji(), FormatUtil.formatUser(moderator), 
                action.getVerb(), FormatUtil.formatFullUser(target), 
                FormatUtil.secondsToTime(minutes*60), reasonF(reason));
    }
    
    public static String modlogCleanFormat(OffsetDateTime time, ZoneId zone, int caseNum, User moderator, int numMessages, GuildMessageChannel channel, String criteria, String reason)
    {
        return String.format(MODLOG_CLEAN_FORMAT, timeF(time, zone), caseNum, Action.CLEAN.getEmoji(), FormatUtil.formatUser(moderator), 
                Action.CLEAN.getVerb(), numMessages, channel.getAsMention(), criteria, reasonF(reason));
    }
    
    public static String modlogStrikeFormat(OffsetDateTime time, ZoneId zone, int caseNum, User moderator, int givenStrikes, int oldStrikes, int newStrikes, User target, String reason)
    {
        return String.format(MODLOG_STRIKE_FORMAT, timeF(time, zone), caseNum, Action.STRIKE.getEmoji(), FormatUtil.formatUser(moderator),
                givenStrikes, oldStrikes, newStrikes, FormatUtil.formatFullUser(target), 
                reasonF(reason));
    }
    
    public static String modlogPardonFormat(OffsetDateTime time, ZoneId zone, int caseNum, User moderator, int pardonedStrikes, int oldStrikes, int newStrikes, User target, String reason)
    {
        return String.format(MODLOG_PARDON_FORMAT, timeF(time, zone), caseNum, Action.PARDON.getEmoji(), FormatUtil.formatUser(moderator),
                pardonedStrikes, oldStrikes, newStrikes, FormatUtil.formatFullUser(target), 
                reasonF(reason));
    }
    
    public static String modlogRaidFormat(OffsetDateTime time, ZoneId zone, int caseNum, User moderator, boolean enabled, String reason)
    {
        return String.format(MODLOG_RAID_FORMAT, timeF(time, zone), caseNum, enabled ? Action.RAIDMODE.getEmoji() : Action.NORAIDMODE.getEmoji(), FormatUtil.formatUser(moderator),
                enabled ? "ENABLED" : "DISABLED", reasonF(reason));
    }
    
    public static int isCase(Message m, int caseNum)
    {
        if(m.getAuthor().getIdLong()!=m.getJDA().getSelfUser().getIdLong())
            return 0;
        String match = "(?is)`\\[.{8}\\]` `\\["+(caseNum==-1 ? "(\\d+)" : caseNum)+"\\]` .+";
        if(m.getContentRaw().matches(match) && (caseNum!=-1 || m.getContentRaw().endsWith(NO_REASON)))
            return caseNum==-1 ? Integer.parseInt(m.getContentRaw().replaceAll(match, "$1")) : caseNum;
        return 0;
    }
    
    // Basiclog methods
    public static String basiclogFormat(OffsetDateTime time, ZoneId zone, String emoji, String content)
    {
        return String.format(BASICLOG_FORMAT, timeF(time, zone), emoji, content);
    }
    
    public static String logMessagesForwards(String title, List<Message> messages)
    {
        StringBuilder sb = new StringBuilder(messageListHeader(title, messages.get(0).getGuildChannel()));
        for(Message message: messages)
            appendMessage(sb, message);
        return sb.toString().trim();
    }
    
    public static String logCachedMessagesForwards(String title, List<CachedMessage> messages, ShardManager shardManager)
    {
        StringBuilder sb = new StringBuilder(messageListHeader(title, messages.get(0).getChannel(shardManager)));
        for(CachedMessage message: messages)
            appendMessage(sb, message, message.getAuthor(shardManager));
        return sb.toString().trim();
    }
    
    public static String logMessagesBackwards(String title, List<Message> messages)
    {
        StringBuilder sb = new StringBuilder(messageListHeader(title, messages.get(0).getGuildChannel()));
        for(int i=messages.size()-1; i>=0; i--)
            appendMessage(sb, messages.get(i));
        return sb.toString().trim();
    }
    
    private static String messageListHeader(String title, GuildMessageChannel channel)
    {
        Guild guild = channel.getGuild();
        return "-- "+title+" -- #"+channel.getName()+" ("+channel.getId()+") -- "+guild.getName()+" ("+guild.getId()+") --";
    }
    
    private static void appendMessage(StringBuilder sb, Message m)
    {
        sb.append("\r\n\r\n[")
            .append(m.getTimeCreated().format(DateTimeFormatter.RFC_1123_DATE_TIME))
            .append("] ").append(m.getAuthor().getName())
            .append(" (").append(m.getAuthor().getId()).append(") : ").append(m.getContentRaw());
        m.getAttachments().forEach(att -> sb.append("\n").append(att.getUrl()));
    }
    
    private static void appendMessage(StringBuilder sb, CachedMessage m, User author)
    {
        sb.append("\r\n\r\n[")
            .append(m.getTimeCreated().format(DateTimeFormatter.RFC_1123_DATE_TIME))
            .append("] ").append(author==null ? m.getUsername() : author.getName())
            .append(" (").append(m.getAuthorId()).append(") : ").append(m.getContentRaw());
        m.getAttachments().forEach(att -> sb.append("\n").append(att.getUrl()));
    }
    
    // Audit logging formats
    // Botが代行した操作の監査ログの理由に、指示したモデレーターを「名前 (ID:…)」で残す。
    // 名前は読む人のためで、読み戻すときはIDだけを使う（名前は変わりうる）
    private final static String A_MOD = "%s (ID:%s)";
    private final static String A_TIME = " (%dm)";
    private final static String A_REASON = ": %s";
    
    private final static String AUDIT_BASIC_FORMAT = A_MOD + A_REASON;
    private final static String AUDIT_TIMED_FORMAT = A_MOD + A_TIME + A_REASON;
    private final static Pattern AUDIT_PATTERN = Pattern.compile("^.{1,40} \\(ID:(\\d{17,20})\\)(?: \\((\\d{1,9})m\\))?: (.*)$", Pattern.DOTALL);
    // Discordの監査ログの理由の上限
    private final static int AUDIT_REASON_MAX_LENGTH = 512;
    
    // Auditlog methods
    public static String auditStrikeReasonFormat(Member moderator, int minutes, int oldstrikes, int newstrikes, String reason)
    {
        return auditReasonFormat(moderator, minutes, "["+oldstrikes+" → "+newstrikes+" strikes] "+reason);
    }
    
    public static String auditReasonFormat(Member moderator, String reason)
    {
        return limitAuditReason(String.format(AUDIT_BASIC_FORMAT, moderator.getUser().getName(), moderator.getId(), reasonF(reason)));
    }
    
    public static String auditReasonFormat(Member moderator, int minutes, String reason)
    {
        if(minutes<=0)
            return auditReasonFormat(moderator, reason);
        return limitAuditReason(String.format(AUDIT_TIMED_FORMAT, moderator.getUser().getName(), moderator.getId(), minutes, reasonF(reason)));
    }
    
    public static ParsedAuditReason parse(Guild guild, String reason)
    {
        if(reason==null || reason.isEmpty())
            return null;
        Matcher m = AUDIT_PATTERN.matcher(reason);
        if(!m.find())
            return null;
        Member moderator = guild.getMemberById(m.group(1));
        if(moderator==null)
            return null;
        int minutes = m.group(2)==null ? 0 : Integer.parseInt(m.group(2));
        return new ParsedAuditReason(moderator, minutes, reasonF(m.group(3)));
    }
    
    public static class ParsedAuditReason
    {
        public final Member moderator;
        public final int minutes;
        public final String reason;
        
        private ParsedAuditReason(Member moderator, int minutes, String reason)
        {
            this.moderator = moderator;
            this.minutes = minutes;
            this.reason = reason;
        }
    }
    
    
    // Private methods
    private static String reasonF(String reason)
    {
        return reason==null || reason.isEmpty() ? NO_REASON : reason;
    }
    
    private static String timeF(OffsetDateTime time, ZoneId zone)
    {
        return time.atZoneSameInstant(zone).format(DateTimeFormatter.ISO_LOCAL_TIME).substring(0,8);
    }
    
    private static String limitAuditReason(String input)
    {
        return input.length()<=AUDIT_REASON_MAX_LENGTH ? input : input.substring(0, AUDIT_REASON_MAX_LENGTH);
    }
}
