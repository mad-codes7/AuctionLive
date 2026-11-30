import { chromium } from 'playwright';
import assert from 'node:assert/strict';
const browser = await chromium.launch({headless:true});
try {
 const page = await browser.newPage({viewport:{width:390,height:844}});
 await page.goto('http://localhost:8080');
 await page.getByRole('heading',{name:'Every bid counts.'}).waitFor();
 await page.getByRole('button',{name:'Switch theme'}).click();
 assert.equal(await page.locator('main').getAttribute('data-theme'),'obsidian');
 await page.reload();
 assert.equal(await page.locator('main').getAttribute('data-theme'),'obsidian');
 await page.getByRole('button',{name:'Create account'}).click();
 await page.getByRole('heading',{name:'Create account'}).waitFor();
 await page.getByLabel('Email',{exact:true}).fill('browser-'+Date.now()+'@example.com');
 await page.getByLabel('Password',{exact:true}).fill('BrowserTest123!');
 await page.getByRole('button',{name:'Register',exact:true}).click();
 await page.getByText('Account created.',{exact:false}).waitFor();
 await page.getByRole('heading',{name:'Sign in'}).waitFor();
 assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth));
 console.log('Browser registration, theme persistence and mobile viewport passed');
} finally { await browser.close(); }
