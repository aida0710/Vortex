import { defineConfig } from 'vitepress';

const REPOSITORY_URL = 'https://github.com/aida0710/mochi-vortex';

// VitePressの標準テーマをそのまま使う。見た目の調整は足さない
export default defineConfig({
  lang: 'ja',
  title: 'Mochi Vortex',
  description: 'Discordのモデレーション用Bot「Mochi Vortex」のドキュメント',
  head: [['link', { rel: 'icon', type: 'image/png', href: '/docs/icon.png' }]],
  // Botのコンテナが、設定画面と同じ場所の /docs/ で配る。単純なファイルの配信なので、拡張子つきのURLにする
  base: '/docs/',
  cleanUrls: false,
  themeConfig: {
    logo: '/icon.png',
    nav: [
      { text: '導入', link: '/setup' },
      { text: 'コマンド一覧', link: '/commands' },
    ],
    sidebar: [
      {
        text: '使う',
        items: [
          { text: 'はじめに', link: '/' },
          { text: '導入', link: '/setup' },
          { text: 'コマンド一覧', link: '/commands' },
          { text: 'ストライクと処罰、AutoMod', link: '/automod' },
          { text: 'ログ', link: '/logs' },
          { text: 'Webの設定画面', link: '/web' },
        ],
      },
      {
        text: '詳しく',
        items: [
          { text: '本家との違い', link: '/differences' },
          { text: '開発', link: '/development' },
        ],
      },
    ],
    socialLinks: [{ icon: 'github', link: REPOSITORY_URL }],
    outline: { label: 'このページの内容', level: [2, 3] },
    docFooter: { prev: '前のページ', next: '次のページ' },
    darkModeSwitchLabel: '表示の色',
    lightModeSwitchTitle: 'ライトに切り替える',
    darkModeSwitchTitle: 'ダークに切り替える',
    sidebarMenuLabel: 'メニュー',
    returnToTopLabel: '上に戻る',
    search: {
      provider: 'local',
      options: {
        translations: {
          button: { buttonText: '検索', buttonAriaLabel: '検索' },
          modal: {
            noResultsText: '見つかりませんでした:',
            resetButtonTitle: '検索の語を消す',
            footer: { selectText: '開く', navigateText: '移動', closeText: '閉じる' },
          },
        },
      },
    },
  },
});
