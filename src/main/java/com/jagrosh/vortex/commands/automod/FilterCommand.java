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
package com.jagrosh.vortex.commands.automod;

import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.automod.Filter;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.config.GuildConfigService.FilterDefinition;
import com.jagrosh.vortex.config.InvalidSettingException;
import com.jagrosh.vortex.database.managers.AutomodManager;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * 禁止語のフィルターの追加・削除・一覧。
 */
public class FilterCommand extends AdminCommand
{
    private final static String NAME_OPTION = "name";
    private final static String STRIKES_OPTION = "strikes";
    private final static String WORDS_OPTION = "words";
    
    public FilterCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("filter", "Modifies the word filter").addSubcommands(
            new SubcommandData("add", "Adds a filter")
                    .addOptions(new OptionData(OptionType.STRING, NAME_OPTION, "Name of the filter", true).setMaxLength(Filter.MAX_NAME_LENGTH))
                    .addOptions(new OptionData(OptionType.INTEGER, STRIKES_OPTION, "Strikes for a message that matches", true)
                            .setRequiredRange(0, AutomodManager.MAX_STRIKES))
                    .addOption(OptionType.STRING, WORDS_OPTION, "Words to filter; \"quotes\" for exact text, `backticks` for a regex, * as a wildcard", true),
            new SubcommandData("remove", "Removes a filter")
                    .addOption(OptionType.STRING, NAME_OPTION, "Name of the filter", true),
            new SubcommandData("list", "Shows the current filters")
        );
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        switch(event.getSubcommandName())
        {
            case "add" -> event.reply(add(event)).queue();
            case "remove" -> event.reply(remove(event)).queue();
            default -> event.replyEmbeds(new EmbedBuilder().setColor(event.getGuild().getSelfMember().getColor())
                    .addField(vortex.getDatabase().filters.getFiltersDisplay(event.getGuild())).build()).queue();
        }
    }
    
    private String add(SlashCommandInteractionEvent event)
    {
        try
        {
            Filter filter = vortex.getGuildConfigService().addFilter(event.getGuild(), new FilterDefinition(
                    event.getOption(NAME_OPTION, OptionMapping::getAsString), 
                    event.getOption(STRIKES_OPTION, OptionMapping::getAsInt), 
                    event.getOption(WORDS_OPTION, OptionMapping::getAsString)));
            return Replies.success("Filter *" + filter.name + "* (`" + filter.strikes + " " + Action.STRIKE.getEmoji() 
                    + "`) successfully created with filtered terms:\n" + filter.printContentEscaped());
        }
        catch(InvalidSettingException invalid)
        {
            return Replies.error(invalid.getMessage());
        }
    }
    
    private String remove(SlashCommandInteractionEvent event)
    {
        String name = event.getOption(NAME_OPTION, OptionMapping::getAsString);
        Filter filter = vortex.getGuildConfigService().removeFilter(event.getGuild(), name);
        return filter == null ? Replies.error("Filter `" + name + "` could not be found") : Replies.success("Removed filter `" + filter.name + "`");
    }
}
