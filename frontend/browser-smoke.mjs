import { chromium } from "playwright";
import assert from "node:assert/strict";
import { mkdir } from "node:fs/promises";
const origin=process.env.AUCTIONLIVE_URL||"http://localhost:8080";
await mkdir("screenshots",{recursive:true});
const browser=await chromium.launch({headless:true,executablePath:process.env.CHROMIUM_PATH||undefined});
const timestamp=Date.now();
async function register(page,email){await page.getByRole("button",{name:"Create account",exact:true}).click();await page.getByLabel("Email",{exact:true}).fill(email);await page.getByLabel("Password",{exact:true}).fill("BrowserTest123!");await page.getByRole("button",{name:"Register",exact:true}).click();await page.getByText("Account created. You are now signed in.").waitFor();}
try{
 const host=await browser.newPage({viewport:{width:1440,height:1000}}),bidder=await browser.newPage({viewport:{width:390,height:844}});
 const hostEmail="browser-host-"+timestamp+"@example.com",bidderEmail="browser-bidder-"+timestamp+"@example.com",title="IPL Browser Auction "+timestamp;
 await host.goto(origin);await host.getByRole("heading",{name:"IPL player auction"}).waitFor();await host.screenshot({path:"screenshots/desktop-obsidian.png",fullPage:true});
 await bidder.goto(origin);await bidder.getByRole("button",{name:"Switch theme"}).click();await bidder.reload();assert.equal(await bidder.locator("main").getAttribute("data-theme"),"minimal");await bidder.screenshot({path:"screenshots/mobile-minimal.png",fullPage:true});
 await register(host,hostEmail);await host.getByLabel("Room title").fill(title);await host.getByRole("button",{name:"Create IPL room"}).click();await host.getByRole("heading",{name:"Configure your IPL auction"}).waitFor();
 await register(bidder,bidderEmail);await bidder.getByRole("searchbox").fill(title);await bidder.getByRole("button",{name:"Enter",exact:true}).click();await bidder.getByRole("heading",{name:title}).waitFor();
 await host.getByRole("button",{name:"Refresh joined players"}).click();await host.getByLabel("Joined account").nth(0).selectOption({label:hostEmail+" · Host"});await host.getByLabel("Franchise").nth(0).selectOption({label:"Chennai Super Kings"});await host.getByLabel("Joined account").nth(1).selectOption({label:bidderEmail});await host.getByLabel("Franchise").nth(1).selectOption({label:"Mumbai Indians"});
 assert.equal(await host.locator(".ipl-set-grid input:checked").count(),39);
 await host.getByRole("button",{name:"Clear all",exact:true}).click();
 assert.equal(await host.getByRole("button",{name:/Start 8-team IPL auction/}).isDisabled(),true);
 await host.getByRole("checkbox",{name:/BA1 · Batters/}).first().check();
 await host.getByRole("button",{name:/Start 8-team IPL auction.*7 players/}).waitFor();
 await host.getByRole("button",{name:"Select all",exact:true}).click();
 await host.getByRole("button",{name:/Start 8-team IPL auction.*282 players/}).click();await host.getByText("6 AI teams", {exact:false}).waitFor();await host.getByRole("button",{name:/Call next player.*Bevon Jacobs/}).click();await host.getByText("LIVE AUCTION").waitFor();
 await bidder.getByRole("button",{name:/All players/}).click();await bidder.getByText("Showing 282 of 282 players").waitFor();
 const setFilter=bidder.locator(".ipl-explorer-tools select").nth(1);
 assert.equal(await setFilter.locator("option").count(),40);
 await setFilter.selectOption("BA1");await bidder.getByText("Showing 7 of 282 players").waitFor();
 await setFilter.selectOption("ALL");await bidder.getByRole("searchbox").fill("Matheesha Pathirana");await bidder.getByText("Matheesha Pathirana",{exact:true}).waitFor();
 await bidder.locator(".ipl-player-grid article").filter({hasText:"Matheesha Pathirana"}).getByText("Base ₹2.00 Cr").waitFor();
 await bidder.getByRole("searchbox").fill("Andries Gous");
 await bidder.locator(".ipl-player-grid article").filter({hasText:"Andries Gous"}).getByText(/Associate/).waitFor();
 await bidder.getByRole("button",{name:"Squads",exact:true}).click();await bidder.getByText("Chennai Super Kings",{exact:false}).first().waitFor();await bidder.getByText("Mumbai Indians",{exact:false}).first().waitFor();
 await bidder.getByRole("button",{name:"Live stage",exact:true}).click();await bidder.locator(".ipl-bid-box input").fill("5000");await bidder.getByRole("button",{name:/Raise paddle/}).click();await bidder.locator(".ipl-current-bid").getByText("Mumbai Indians",{exact:false}).first().waitFor();
 await bidder.screenshot({path:"screenshots/mobile-ipl-room.png",fullPage:true});assert.ok(await bidder.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth));
 console.log("IPL setup, 2 human franchises, 6 AI teams, 282-player explorer, 39 sets, official reserve price, squads, live bidding and mobile layout passed");
}finally{await browser.close();}
