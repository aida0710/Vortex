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
package com.jagrosh.vortex.commands;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import net.dv8tion.jda.api.interactions.DiscordLocale;
import net.dv8tion.jda.api.interactions.commands.Command;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * スラッシュコマンドの説明と、選択肢の名前の日本語訳。
 * コマンドの説明は、サーバーの設定ではなく、見ている人のDiscordの表示言語で切り替わる。
 */
public class CommandDescriptions
{
    private final static String RESOURCE = "/command_descriptions_ja.properties";
    
    private final Properties japanese = new Properties();
    
    public CommandDescriptions()
    {
        try(InputStream stream = CommandDescriptions.class.getResourceAsStream(RESOURCE))
        {
            if(stream == null)
                throw new IllegalStateException("Missing " + RESOURCE);
            japanese.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        catch(IOException failure)
        {
            throw new UncheckedIOException(failure);
        }
    }
    
    /**
     * コマンドと、そのサブコマンド・オプション・選択肢に、日本語の説明と名前を付ける。
     * 
     * @return 日本語の説明が無かったもののキー
     */
    public Set<String> addJapanese(SlashCommandData command)
    {
        Set<String> missing = new TreeSet<>();
        String commandKey = command.getName();
        String commandDescription = japanese.getProperty(commandKey);
        if(commandDescription == null)
            missing.add(commandKey);
        else
            command.setDescriptionLocalization(DiscordLocale.JAPANESE, commandDescription);
        addToOptions(commandKey, command.getOptions(), missing);
        for(SubcommandData subcommand: command.getSubcommands())
        {
            String subcommandKey = commandKey + "." + subcommand.getName();
            String subcommandDescription = japanese.getProperty(subcommandKey);
            if(subcommandDescription == null)
                missing.add(subcommandKey);
            else
                subcommand.setDescriptionLocalization(DiscordLocale.JAPANESE, subcommandDescription);
            addToOptions(subcommandKey, subcommand.getOptions(), missing);
        }
        return missing;
    }
    
    private void addToOptions(String parentKey, Iterable<OptionData> options, Set<String> missing)
    {
        for(OptionData option: options)
        {
            String optionKey = parentKey + "." + option.getName();
            String description = japanese.getProperty(optionKey);
            if(description == null)
                missing.add(optionKey);
            else
                option.setDescriptionLocalization(DiscordLocale.JAPANESE, description);
            for(Command.Choice choice: option.getChoices())
            {
                String choiceKey = optionKey + ".choice." + choice.getAsString();
                String name = japanese.getProperty(choiceKey);
                if(name == null)
                    missing.add(choiceKey);
                else
                    choice.setNameLocalization(DiscordLocale.JAPANESE, name);
            }
        }
    }
    
    /**
     * @return 訳を持っているキーの一覧
     */
    public Set<String> keys()
    {
        return new TreeSet<>(japanese.stringPropertyNames());
    }
}
