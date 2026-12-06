const { chromium } = require(process.env.PW_ROOT + '/playwright');
const fs = require('fs');

const launcher = `
<svg xmlns="http://www.w3.org/2000/svg" width="100%" height="100%" viewBox="0 0 108 108">
  <rect width="108" height="108" rx="24" fill="#0E9F6E"/>
  <polygon points="54,23 85,39 54,55 23,39" fill="#FFFFFF"/>
  <polygon points="23,39 54,55 54,88 23,72" fill="#D8F3E7"/>
  <polygon points="85,39 54,55 54,88 85,72" fill="#B7E8D3"/>
</svg>`;

const stat = `
<svg xmlns="http://www.w3.org/2000/svg" width="100%" height="100%" viewBox="0 0 24 24"
     fill="none" stroke="#ffffff" stroke-width="1.7" stroke-linejoin="round" stroke-linecap="round">
  <path d="M12 2.6 20.4 7v10L12 21.4 3.6 17V7z"/>
  <path d="M3.6 7 12 11.6 20.4 7"/>
  <path d="M12 11.6v9.8"/>
</svg>`;

const jobs = [
  ['mipmap-mdpi/ic_launcher.png', 48, launcher],
  ['mipmap-hdpi/ic_launcher.png', 72, launcher],
  ['mipmap-xhdpi/ic_launcher.png', 96, launcher],
  ['mipmap-xxhdpi/ic_launcher.png', 144, launcher],
  ['mipmap-xxxhdpi/ic_launcher.png', 192, launcher],
  ['drawable-mdpi/ic_stat.png', 24, stat],
  ['drawable-hdpi/ic_stat.png', 36, stat],
  ['drawable-xhdpi/ic_stat.png', 48, stat],
  ['drawable-xxhdpi/ic_stat.png', 72, stat],
];

(async () => {
  const browser = await chromium.launch();
  for (const [out, size, svg] of jobs) {
    const page = await browser.newPage({
      viewport: { width: size, height: size },
      deviceScaleFactor: 1,
    });
    await page.setContent(
      `<html><body style="margin:0;background:transparent;width:${size}px;height:${size}px;overflow:hidden">` +
      svg.replace('width="100%"', `width="${size}"`).replace('height="100%"', `height="${size}"`) +
      `</body></html>`
    );
    const path = process.argv[2] + '/app/res/' + out;
    fs.mkdirSync(path.substring(0, path.lastIndexOf('/')), { recursive: true });
    await page.screenshot({ path, omitBackground: true });
    await page.close();
    console.log('  ' + out + '  ' + size + 'px');
  }
  await browser.close();
})();
