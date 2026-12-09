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
package com.jagrosh.vortex.commands.tools;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.utils.FormatUtil;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audit.ActionType;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.requests.restaction.pagination.AuditLogPaginationAction;

/**
 * 監査ログの直近の記録を表示する。
 */
public class AuditCommand extends ModeratorCommand
{
    private final static String USER_OPTION = "user";
    private final static String ACTION_OPTION = "action";
    private final static String LINESTART = "▫"; // ▫
    private final static int ENTRIES_SHOWN = 10;
    
    public AuditCommand(Vortex vortex)
    {
        super(vortex, Permission.VIEW_AUDIT_LOGS);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("audit", "Shows recent audit log entries")
                .addOption(OptionType.USER, USER_OPTION, "Only entries by this user", false)
                .addOption(OptionType.STRING, ACTION_OPTION, "Only entries of this action, such as BAN, KICK or MESSAGE_DELETE", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        if(!ensureBotPermissions(event, Permission.VIEW_AUDIT_LOGS))
            return;
        AuditLogPaginationAction action = event.getGuild().retrieveAuditLogs().cache(false).limit(ENTRIES_SHOWN);
        User user = event.getOption(USER_OPTION, OptionMapping::getAsUser);
        if(user != null)
            action = action.user(user);
        String actionName = event.getOption(ACTION_OPTION, OptionMapping::getAsString);
        if(actionName != null)
        {
            ActionType type = actionTypeOf(actionName);
            if(type == null)
            {
                event.reply(Replies.error("`"+actionName+"` is not a valid action. Examples: `BAN`, `KICK`, `MEMBER_ROLE_UPDATE`, `MESSAGE_DELETE`, `CHANNEL_CREATE`."))
                        .setEphemeral(true).queue();
                return;
            }
            action = action.type(type);
        }
        event.deferReply().queue();
        action.queue(entries -> 
        {
            if(entries.isEmpty())
            {
                event.getHook().sendMessage(Replies.warning("No audit log entries found matching your criteria")).queue();
                return;
            }
            EmbedBuilder embed = new EmbedBuilder().setColor(event.getGuild().getSelfMember().getColor());
            entries.forEach(entry -> embed.addField(titleCase(entry.getType().name()), describe(entry), true));
            event.getHook().sendMessage(Replies.success("Recent Audit Logs in **"+event.getGuild().getName()+"**:")).setEmbeds(embed.build()).queue();
        }, failure -> event.getHook().sendMessage(Replies.warning("Failed to retrieve audit logs")).queue());
    }
    
    private static ActionType actionTypeOf(String name)
    {
        String wanted = name.toLowerCase().replace("_", "").replace(" ", "");
        return Arrays.stream(ActionType.values())
                .filter(type -> type.name().toLowerCase().replace("_", "").equals(wanted))
                .findFirst().orElse(null);
    }
    
    private static String describe(AuditLogEntry entry)
    {
        StringBuilder sb = new StringBuilder();
        sb.append(LINESTART).append("User: ").append(entry.getUser() == null ? "Unknown" : FormatUtil.formatFullUser(entry.getUser()));
        sb.append("\n").append(LINESTART).append(titleCase(entry.getTargetType().name())).append(" ID: ").append(entry.getTargetId());
        entry.getChanges().forEach((key, change) -> sb.append("\n").append(LINESTART).append(titleCase(key)).append(": ")
                .append(change.getOldValue() == null ? "" : "**"+change.getOldValue()+"**")
                .append(change.getOldValue() == null || change.getNewValue() == null ? "" : " → ")
                .append(change.getNewValue() == null ? "" : "**"+change.getNewValue()+"**"));
        entry.getOptions().forEach((key, value) -> sb.append("\n").append(LINESTART).append(titleCase(key)).append(": **").append(value).append("**"));
        if(entry.getReason() != null)
            sb.append("\n").append(LINESTART).append("Reason: ").append(entry.getReason());
        sb.append("\n").append(LINESTART).append("Time: **").append(entry.getTimeCreated().format(DateTimeFormatter.RFC_1123_DATE_TIME)).append("**\n​");
        return sb.length() > MessageEmbed.VALUE_MAX_LENGTH ? sb.substring(0, MessageEmbed.VALUE_MAX_LENGTH - 4) + " ..." : sb.toString();
    }
    
    /**
     * @return MEMBER_ROLE_UPDATE や default_message_notifications を「Member Role Update」のように直したもの
     */
    private static String titleCase(String snakeCase)
    {
        StringBuilder sb = new StringBuilder();
        for(String word: snakeCase.split("_"))
            if(!word.isEmpty())
                sb.append(sb.length() == 0 ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase());
        return sb.toString();
    }
}
