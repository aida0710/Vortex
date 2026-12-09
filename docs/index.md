# Mochi Vortex

Mochi Vortexは、Discordのサーバーを荒らしから守り、モデレーションの作業を軽くするBotです。

- [導入](setup.md): Botの作成、起動、設定項目、更新とバックアップ
- [コマンド一覧](commands.md)
- [ストライクと処罰、AutoMod](automod.md)
- [ログ](logs.md)
- [Webの設定画面](web.md)
- [本家との違い](differences.md)
- [開発](development.md): ソースの構成、ビルド、テスト、文言の追加

## 最初にやること

1. [導入](setup.md)の手順でBotを起動し、サーバーに招待します。
2. `/log`でモデレーションログの出力先を決めます（例: `/log type:Moderation Logs channel:#mod-log`）。
3. `/punishment`で処罰を1つ以上決めます（例: ストライク3でミュート30分、5でBAN）。
4. `/setup automod`で、AutoModを勧める設定で有効にします。
5. `/settings`で今の設定を確かめます。

Botが返す文の言語は、サーバーごとに`/language`で日本語と英語を切り替えられます。

## 権利表示

- Mochi Vortexは、John Grosh（jagrosh）さんの[Vortex](https://github.com/jagrosh/Vortex)をもとにしています。ライセンスはApache License 2.0です。
- アイコンは[いらすとや](https://www.irasutoya.com/)の素材です。
