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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.utils.FormatUtil;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * このサーバーの設定をまとめて表示する。
 */
public class SettingsCommand extends AdminCommand
{
    public SettingsCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("settings", "Shows the current settings of this server");
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Guild guild = event.getGuild();
        event.reply(FormatUtil.filterEveryone(text(event).text("settings.title", guild.getSelfMember().getUser().getName(), guild.getName())))
                .setEmbeds(new EmbedBuilder()
                        .addField(vortex.getDatabase().settings.getSettingsDisplay(guild, text(event)))
                        .addField(vortex.getDatabase().actions.getAllPunishmentsDisplay(guild, text(event)))
                        .addField(vortex.getDatabase().automod.getSettingsDisplay(guild, text(event)))
                        .addField(vortex.getDatabase().spamRules.getRulesDisplay(guild, text(event)))
                        .addField(vortex.getDatabase().protection.getSettingsDisplay(guild, text(event)))
                        .addField(vortex.getDatabase().filters.getFiltersDisplay(guild, text(event)))
                        .setColor(guild.getSelfMember().getColor())
                        .build())
                .queue();
    }
}
