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
package com.jagrosh.vortex.commands.tools;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.backup.BackupDiff;
import com.jagrosh.vortex.backup.BackupRestorer;
import com.jagrosh.vortex.backup.BackupStore;
import com.jagrosh.vortex.backup.ServerBackup;
import com.jagrosh.vortex.backup.ServerSnapshot;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.LogUtil;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * サーバーのロールとチャンネルの構成の控えを作る・一覧にする・控えから無くなったものを作り直す。
 */
public class BackupCommand extends AdminCommand
{
    private final static String NUMBER_OPTION = "number";
    private final static String CONFIRM_OPTION = "confirm";
    // 一覧に書き出す名前の文字数の上限（1つのメッセージに収めるため）
    private final static int MAX_NAMES_LENGTH = Message.MAX_CONTENT_LENGTH - 400;
    
    public BackupCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("backup", "Saves the roles and channels of this server, and recreates the ones that were deleted").addSubcommands(
                new SubcommandData("create", "Saves the current roles and channels (the newest " + BackupStore.MAX_BACKUPS_PER_GUILD + " backups are kept)"),
                new SubcommandData("list", "Shows the saved backups"),
                new SubcommandData("restore", "Recreates roles and channels that are in a backup but no longer exist; nothing is deleted or changed")
                        .addOptions(new OptionData(OptionType.INTEGER, NUMBER_OPTION, "Number of the backup in /backup list (1 is the newest)", true)
                                .setRequiredRange(1, BackupStore.MAX_BACKUPS_PER_GUILD))
                        .addOption(OptionType.BOOLEAN, CONFIRM_OPTION, "Actually recreate them (shows what would be recreated if omitted)", false));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        switch(event.getSubcommandName())
        {
            case "create" -> create(event);
            case "list" -> list(event);
            default -> restore(event);
        }
    }
    
    private void create(SlashCommandInteractionEvent event)
    {
        Duration wait = vortex.getBackupStore().untilNextAllowed(event.getGuild().getIdLong(), Instant.now().getEpochSecond());
        if(!wait.isZero())
        {
            event.reply(Replies.error(text(event).text("backup.tooSoon", BackupStore.MIN_INTERVAL.toMinutes(), wait.toMinutes() + 1))).queue();
            return;
        }
        ServerBackup backup = ServerSnapshot.of(event.getGuild());
        vortex.getBackupStore().save(event.getGuild().getIdLong(), backup);
        event.reply(Replies.success(text(event).text("backup.created", backup.roles().size(), backup.channels().size()))).queue();
    }
    
    private void list(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        List<ServerBackup> backups = vortex.getBackupStore().list(event.getGuild().getIdLong());
        if(backups.isEmpty())
        {
            event.reply(Replies.warning(t.text("backup.none"))).queue();
            return;
        }
        StringBuilder lines = new StringBuilder(Replies.success(t.text("backup.listTitle")));
        for(int i = 0; i < backups.size(); i++)
            lines.append("\n").append(t.text("backup.listLine", i + 1, "<t:" + backups.get(i).createdEpochSeconds() + ":f>", 
                    backups.get(i).roles().size(), backups.get(i).channels().size()));
        event.reply(lines.toString()).queue();
    }
    
    private void restore(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        Guild guild = event.getGuild();
        List<ServerBackup> backups = vortex.getBackupStore().list(guild.getIdLong());
        int number = event.getOption(NUMBER_OPTION, OptionMapping::getAsInt);
        if(number > backups.size())
        {
            event.reply(Replies.error(t.text("backup.noSuchBackup", number))).queue();
            return;
        }
        ServerBackup backup = backups.get(number - 1);
        BackupDiff missing = BackupDiff.missingFrom(backup, ServerSnapshot.existingRoles(guild), ServerSnapshot.existingChannels(guild));
        if(missing.isEmpty())
        {
            event.reply(Replies.success(t.text("backup.nothingMissing"))).queue();
            return;
        }
        List<String> names = new ArrayList<>();
        missing.roles().forEach(role -> names.add("@" + role.name()));
        missing.channels().forEach(channel -> names.add("#" + channel.name()));
        if(!event.getOption(CONFIRM_OPTION, false, OptionMapping::getAsBoolean))
        {
            event.reply(FormatUtil.filterEveryone(Replies.warning(t.text("backup.preview", missing.roles().size(), missing.channels().size(), 
                    number, joined(names))))).queue();
            return;
        }
        if(!ensureBotPermissions(event, Permission.MANAGE_ROLES, Permission.MANAGE_CHANNEL))
            return;
        event.deferReply().queue();
        String audit = LogUtil.auditReasonFormat(event.getMember(), "Backup restore");
        runDeferred(event, () -> 
        {
            BackupRestorer.Result result = new BackupRestorer(guild, audit).restore(backup, missing);
            String report = Replies.success(t.text("backup.restored", result.created().size())) 
                    + (result.failed().isEmpty() ? "" : "\n" + Replies.warning(t.text("backup.restoreFailed", joined(result.failed()))))
                    + "\n" + t.text("backup.restoreNote");
            event.getHook().sendMessage(FormatUtil.filterEveryone(report)).queue();
        });
    }
    
    private static String joined(List<String> names)
    {
        String joined = "`" + String.join("`, `", names) + "`";
        return joined.length() <= MAX_NAMES_LENGTH ? joined : joined.substring(0, MAX_NAMES_LENGTH) + "…";
    }
}
