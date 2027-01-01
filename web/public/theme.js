// Seçilen tema (src/styles/theme.ts) sayfa çizilmeden uygulanır; yanlış tema bir an görünmez.
// Ayrı dosyadadır, çünkü sayfanın güvenlik başlığı index.html içine yazılan kodu çalıştırmaz.
const savedTheme = localStorage.getItem('sahabul.theme')
if (savedTheme === 'light' || savedTheme === 'dark') document.documentElement.dataset.theme = savedTheme
