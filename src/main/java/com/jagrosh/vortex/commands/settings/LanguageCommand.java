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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Language;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * このサーバーでBotが返す文（コマンドの応答、ログ、処罰の通知）の言語の表示と設定。
 */
public class LanguageCommand extends AdminCommand
{
    private final static String LANGUAGE_OPTION = "language";
    
    public LanguageCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        OptionData language = new OptionData(OptionType.STRING, LANGUAGE_OPTION, "Language to use (shows the current language if omitted)", false);
        for(Language choice: Language.values())
            language.addChoice(choice.displayName, choice.code);
        return guildCommand("language", "Views or sets the language the bot replies in on this server").addOptions(language);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        String code = event.getOption(LANGUAGE_OPTION, OptionMapping::getAsString);
        if(code == null)
        {
            event.reply(Replies.success(text(event).text("language.current", text(event).language().displayName))).queue();
            return;
        }
        Language language = Language.ofCode(code);
        vortex.getGuildConfigService().setLanguage(event.getGuild(), language);
        // 応答は、切り替えたあとの言語で返す
        event.reply(Replies.success(text(event).text("language.set", language.displayName))).queue();
    }
}
