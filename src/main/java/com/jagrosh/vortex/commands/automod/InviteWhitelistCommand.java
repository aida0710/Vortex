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
package com.jagrosh.vortex.commands.automod;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import java.util.List;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * 招待リンクを貼ってよいサーバー（招待ホワイトリスト）の追加・削除・一覧。
 */
public class InviteWhitelistCommand extends AdminCommand
{
    private final static String SERVER_ID_OPTION = "server_id";
    
    public InviteWhitelistCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("invitewhitelist", "Sets servers whose invite links are allowed").addSubcommands(
            new SubcommandData("add", "Allows invite links to a server")
                    .addOption(OptionType.STRING, SERVER_ID_OPTION, "ID of the server to allow", true),
            new SubcommandData("remove", "Stops allowing invite links to a server")
                    .addOption(OptionType.STRING, SERVER_ID_OPTION, "ID of the server to remove", true),
            new SubcommandData("list", "Shows the allowed servers")
        );
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        if(event.getSubcommandName().equals("list"))
        {
            List<Long> whitelist = vortex.getDatabase().inviteWhitelist.readWhitelist(event.getGuild());
            event.reply(Replies.success(t.text("whitelist.list", whitelist.isEmpty() ? t.text("whitelist.none") 
                    : "`" + whitelist.stream().map(String::valueOf).collect(Collectors.joining("`, `")) + "`"))).queue();
            return;
        }
        long serverId;
        try
        {
            serverId = Long.parseUnsignedLong(event.getOption(SERVER_ID_OPTION, OptionMapping::getAsString).trim());
        }
        catch(NumberFormatException notAnId)
        {
            event.reply(Replies.warning(t.text("whitelist.invalidId"))).setEphemeral(true).queue();
            return;
        }
        if(event.getSubcommandName().equals("add"))
            event.reply(vortex.getDatabase().inviteWhitelist.addToWhitelist(event.getGuild(), serverId) 
                    ? Replies.success(t.text("whitelist.modified")) : Replies.warning(t.text("whitelist.alreadyListed"))).queue();
        else
            event.reply(vortex.getDatabase().inviteWhitelist.removeFromWhitelist(event.getGuild(), serverId) 
                    ? Replies.success(t.text("whitelist.modified")) : Replies.warning(t.text("whitelist.notListed"))).queue();
    }
}
