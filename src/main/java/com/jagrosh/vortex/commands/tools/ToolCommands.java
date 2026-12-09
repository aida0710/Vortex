/*
 * Copyright 2016-2021 John Grosh (jagrosh).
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
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.commands.SlashCommand;
import com.jagrosh.vortex.database.Database;
import com.jagrosh.vortex.utils.OtherUtil;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Invite;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.utils.FileUpload;
import org.json.JSONObject;

/**
 * 小さな道具のコマンド（/dehoist /export /inviteprune /reload）。
 */
public class ToolCommands
{
    private final static String CHARACTER_OPTION = "character";
    private final static String USES_OPTION = "uses";
    private final static String LIST_OPTION = "list";
    // /inviteprune で指定できる使用回数の上限。多く使われた招待をまとめて消す事故を防ぐ
    private final static int MAX_PRUNE_USES = 50;
    
    public static List<SlashCommand> all(Vortex vortex)
    {
        return List.of(new DehoistCommand(vortex), new ExportCommand(vortex), new InvitePruneCommand(vortex), new ReloadCommand(vortex));
    }
    
    /**
     * 記号で始まる名前のメンバーを、まとめてdehoistする。
     */
    private static class DehoistCommand extends ModeratorCommand
    {
        private DehoistCommand(Vortex vortex)
        {
            super(vortex, Permission.NICKNAME_MANAGE);
        }

        @Override
        public SlashCommandData data()
        {
            return guildCommand("dehoist", "Changes nicknames that start with a symbol to push them to the top of the member list")
                    .addOption(OptionType.STRING, CHARACTER_OPTION, "Dehoist names starting with this character or higher (default !)", false);
        }

        @Override
        public void execute(SlashCommandInteractionEvent event)
        {
            if(!ensureBotPermissions(event, Permission.NICKNAME_MANAGE))
                return;
            String character = event.getOption(CHARACTER_OPTION, String.valueOf(OtherUtil.DEHOIST_ORIGINAL[0]), OptionMapping::getAsString);
            if(character.length() != 1 || new String(OtherUtil.DEHOIST_ORIGINAL).indexOf(character.charAt(0)) == -1)
            {
                event.reply(Replies.error(text(event).text("settingError.invalidDehoistCharacter", OtherUtil.DEHOIST_JOINED))).setEphemeral(true).queue();
                return;
            }
            char symbol = character.charAt(0);
            long count = event.getGuild().getMembers().stream().filter(member -> OtherUtil.dehoist(member, symbol)).count();
            event.reply(Replies.success(text(event).text("dehoist.started", count, symbol))).queue();
        }
    }
    
    /**
     * このサーバーについて保存しているデータを、JSONファイルで書き出す。
     */
    private static class ExportCommand extends AdminCommand
    {
        private ExportCommand(Vortex vortex)
        {
            super(vortex);
        }

        @Override
        public SlashCommandData data()
        {
            return guildCommand("export", "Exports all data stored about this server as a JSON file");
        }

        @Override
        public void execute(SlashCommandInteractionEvent event)
        {
            Guild guild = event.getGuild();
            Database db = vortex.getDatabase();
            JSONObject exported = new JSONObject()
                    .put("automod", db.automod.getSettingsJson(guild))
                    .put("spamRules", db.spamRules.getRulesJson(guild))
                    .put("protection", db.protection.getSettingsJson(guild))
                    .put("enabledFeatures", db.toggles.getEnabledJson(guild))
                    .put("settings", db.settings.getSettingsJson(guild))
                    .put("ignores", db.ignores.getIgnoresJson(guild))
                    .put("strikes", db.strikes.getAllStrikesJson(guild))
                    .put("punishments", db.actions.getAllPunishmentsJson(guild))
                    .put("tempmutes", db.tempmutes.getAllMutesJson(guild))
                    .put("tempbans", db.tempbans.getAllBansJson(guild))
                    .put("tempslowmodes", db.tempslowmodes.getAllSlowmodesJson(guild))
                    .put("inviteWhitelist", db.inviteWhitelist.getWhitelistJson(guild))
                    .put("filters", db.filters.getFiltersJson(guild));
            // ストライクなどメンバーの情報を含むので、実行した本人にだけ見せる
            event.replyFiles(FileUpload.fromData(exported.toString(1).getBytes(StandardCharsets.UTF_8), "vortex_data_" + guild.getId() + ".json"))
                    .setEphemeral(true).queue();
        }
    }
    
    /**
     * あまり使われていない招待リンクを、まとめて削除する。
     */
    private static class InvitePruneCommand extends AdminCommand
    {
        private InvitePruneCommand(Vortex vortex)
        {
            super(vortex);
        }

        @Override
        public SlashCommandData data()
        {
            return guildCommand("inviteprune", "Deletes invites created by members that have few uses")
                    .addOptions(new OptionData(OptionType.INTEGER, USES_OPTION, "Delete invites with this many uses or fewer (default 1)", false)
                            .setRequiredRange(0, MAX_PRUNE_USES));
        }

        @Override
        public void execute(SlashCommandInteractionEvent event)
        {
            if(!ensureBotPermissions(event, Permission.MANAGE_SERVER))
                return;
            int uses = event.getOption(USES_OPTION, 1, OptionMapping::getAsInt);
            event.deferReply().queue();
            event.getGuild().retrieveInvites().queue(invites -> 
            {
                List<Invite> toPrune = invites.stream()
                        .filter(invite -> invite.getInviter() != null && !invite.getInviter().isBot() && invite.getUses() <= uses)
                        .collect(Collectors.toList());
                toPrune.forEach(invite -> invite.delete().queue());
                event.getHook().sendMessage(Replies.success(text(event).text("inviteprune.started", toPrune.size(), uses))).queue();
            }, failure -> event.getHook().sendMessage(Replies.error(text(event).text("inviteprune.failed"))).queue());
        }
    }
    
    /**
     * lists/ のファイル（コピペ、リファラルのドメイン、安全なドメイン）を読み直す。Botの所有者だけが使える。
     */
    private static class ReloadCommand extends AdminCommand
    {
        private ReloadCommand(Vortex vortex)
        {
            super(vortex);
        }

        @Override
        public SlashCommandData data()
        {
            return guildCommand("reload", "Reloads a list file (administrators only)")
                    .addOptions(new OptionData(OptionType.STRING, LIST_OPTION, "List to reload", true)
                            .addChoice("Referral domains", "ref").addChoice("Safe domains", "safe").addChoice("Copypastas", "copy"));
        }

        @Override
        public boolean isAllowed(SlashCommandInteractionEvent event)
        {
            // 一覧はBot全体で共有するので、サーバーの設定を変えられる人（サーバー管理）より絞って、管理者だけにする
            return event.getMember().hasPermission(Permission.ADMINISTRATOR);
        }

        @Override
        public void execute(SlashCommandInteractionEvent event)
        {
            switch(event.getOption(LIST_OPTION, OptionMapping::getAsString))
            {
                case "ref" -> vortex.getAutoMod().loadReferralDomains();
                case "safe" -> vortex.getAutoMod().loadSafeDomains();
                default -> vortex.getAutoMod().loadCopypastas();
            }
            event.reply(Replies.success(text(event).text("reload.done"))).setEphemeral(true).queue();
        }
    }
}
