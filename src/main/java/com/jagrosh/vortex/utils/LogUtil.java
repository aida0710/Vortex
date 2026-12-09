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
package com.jagrosh.vortex.utils;

import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.i18n.Localizer;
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
    // 理由が指定されなかったときに書く文字列。/reason が「理由の無いケース」を探すのに使うので、訳さない
    private final static String NO_REASON = "[no reason specified]";
    
    // モデレーションログの行の、Botが読み戻す部分（訳さない）。
    // 行頭の「`[時刻]` `[ケース番号]`」からケース番号を取り出し、末尾の「`[ Reason ]`」以降を /reason が書き換える
    private final static String LOG_TIME = "`[%s]`";
    private final static String MODLOG_CASE = " `[%d]`";
    private final static String REASON_HEADING = "\n`[ Reason ]` ";
    
    private final static String BASICLOG_FORMAT = LOG_TIME + " %s %s";
    
    // Modlog methods
    public static String modlogUserFormat(Localizer t, OffsetDateTime time, ZoneId zone, int caseNum, User moderator, Action action, User target, String reason)
    {
        return modlogLine(time, zone, caseNum, action.getEmoji(), reason, 
                t.text("modlog.user", FormatUtil.formatUser(moderator), t.text("logverb." + action.name()), FormatUtil.formatFullUser(target)));
    }
    
    public static String modlogTimeFormat(Localizer t, OffsetDateTime time, ZoneId zone, int caseNum, User moderator, Action action, long minutes, User target, String reason)
    {
        return modlogLine(time, zone, caseNum, action.getEmoji(), reason, 
                t.text("modlog.timed", FormatUtil.formatUser(moderator), t.text("logverb." + action.name()), FormatUtil.formatFullUser(target), 
                        FormatUtil.secondsToTime(minutes*60, t)));
    }
    
    public static String modlogCleanFormat(Localizer t, OffsetDateTime time, ZoneId zone, int caseNum, User moderator, int numMessages, GuildMessageChannel channel, String criteria, String reason)
    {
        return modlogLine(time, zone, caseNum, Action.CLEAN.getEmoji(), reason, 
                t.text("modlog.clean", FormatUtil.formatUser(moderator), numMessages, channel.getAsMention(), criteria));
    }
    
    public static String modlogStrikeFormat(Localizer t, OffsetDateTime time, ZoneId zone, int caseNum, User moderator, int givenStrikes, int oldStrikes, int newStrikes, User target, String reason)
    {
        return modlogLine(time, zone, caseNum, Action.STRIKE.getEmoji(), reason, 
                t.text("modlog.strike", FormatUtil.formatUser(moderator), givenStrikes, oldStrikes, newStrikes, FormatUtil.formatFullUser(target)));
    }
    
    public static String modlogPardonFormat(Localizer t, OffsetDateTime time, ZoneId zone, int caseNum, User moderator, int pardonedStrikes, int oldStrikes, int newStrikes, User target, String reason)
    {
        return modlogLine(time, zone, caseNum, Action.PARDON.getEmoji(), reason, 
                t.text("modlog.pardon", FormatUtil.formatUser(moderator), pardonedStrikes, oldStrikes, newStrikes, FormatUtil.formatFullUser(target)));
    }
    
    public static String modlogRaidFormat(Localizer t, OffsetDateTime time, ZoneId zone, int caseNum, User moderator, boolean enabled, String reason)
    {
        return modlogLine(time, zone, caseNum, enabled ? Action.RAIDMODE.getEmoji() : Action.NORAIDMODE.getEmoji(), reason, 
                t.text("modlog.raid", FormatUtil.formatUser(moderator), t.text(enabled ? "modlog.raidEnabled" : "modlog.raidDisabled")));
    }
    
    /**
     * @param description 何が起きたかを、サーバーの言語で書いた文
     */
    private static String modlogLine(OffsetDateTime time, ZoneId zone, int caseNum, String emoji, String reason, String description)
    {
        return String.format(LOG_TIME + MODLOG_CASE, timeF(time, zone), caseNum) + " " + emoji + " " + description + REASON_HEADING + reasonF(reason);
    }
    
    /**
     * @return モデレーションログの行に書かれている理由。理由の見出しが無ければ空文字
     */
    public static String reasonOf(String modlogLine)
    {
        int heading = modlogLine.indexOf(REASON_HEADING);
        return heading == -1 ? "" : modlogLine.substring(heading + REASON_HEADING.length());
    }
    
    /**
     * @return モデレーションログの行の理由を、newReason に書き換えたもの
     */
    public static String withReason(String modlogLine, String newReason)
    {
        int heading = modlogLine.indexOf(REASON_HEADING);
        return (heading == -1 ? modlogLine : modlogLine.substring(0, heading)) + REASON_HEADING + newReason;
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
