import { chromium } from "playwright";
import assert from "node:assert/strict";
import { mkdir } from "node:fs/promises";

const origin = process.env.AUCTIONLIVE_URL || "http://localhost:8080";
await mkdir("screenshots", { recursive: true });
const browser = await chromium.launch({
  headless: true,
  executablePath: process.env.CHROMIUM_PATH || undefined,
});
const timestamp = Date.now();

async function register(page, email) {
  await page
    .getByRole("button", { name: "Create account", exact: true })
    .click();
  await page.getByLabel("Email", { exact: true }).fill(email);
  await page.getByLabel("Password", { exact: true }).fill("BrowserTest123!");
  await page.getByRole("button", { name: "Register", exact: true }).click();
  await page.getByText("Account created. You are now signed in.").waitFor();
}

try {
  const host = await browser.newPage({
    viewport: { width: 1440, height: 1000 },
  });
  const bidder = await browser.newPage({
    viewport: { width: 390, height: 844 },
  });
  const bidderEmail = "browser-bidder-" + timestamp + "@example.com";
  const title = "IPL Browser Auction " + timestamp;

  await host.goto(origin);
  await host.getByRole("heading", { name: "IPL player auction" }).waitFor();
  await host.screenshot({
    path: "screenshots/desktop-obsidian.png",
    fullPage: true,
  });
  await bidder.goto(origin);
  await bidder.getByRole("button", { name: "Switch theme" }).click();
  await bidder.reload();
  assert.equal(
    await bidder.locator("main").getAttribute("data-theme"),
    "minimal",
  );
  await bidder.screenshot({
    path: "screenshots/mobile-minimal.png",
    fullPage: true,
  });

  await register(host, "browser-host-" + timestamp + "@example.com");
  await host.getByLabel("Room title").fill(title);
  await host.getByRole("button", { name: "Create IPL room" }).click();
  await host.getByRole("heading", { name: title }).waitFor();
  await host.getByLabel("Player name").fill("Demo Wicketkeeper");
  await host
    .getByRole("combobox", { name: /^Playing role/ })
    .selectOption("Wicketkeeper");
  await host.getByLabel("Duration seconds").fill("25");
  await host.getByRole("button", { name: "Add player", exact: true }).click();
  await host.getByRole("heading", { name: "Demo Wicketkeeper" }).waitFor();

  await register(bidder, bidderEmail);
  await bidder.getByRole("searchbox").fill(title);
  await bidder.getByRole("button", { name: "Watch", exact: true }).click();
  await bidder
    .getByText("Spectator", { exact: false })
    .filter({ hasText: /^Spectator/ })
    .waitFor();
  await bidder.getByRole("button", { name: /Back to lobby/ }).click();
  await bidder.getByRole("button", { name: "Enter", exact: true }).click();
  await bidder.getByRole("heading", { name: title }).waitFor();

  await host.getByRole("button", { name: "Load bidders" }).click();
  await host.getByLabel("Team owner").selectOption({ label: bidderEmail });
  await host.getByLabel("Franchise name").fill("Mumbai Indians");
  await host.getByRole("button", { name: "Assign franchise" }).click();
  await host.getByRole("button", { name: "Start bidding" }).click();

  await bidder.getByRole("button", { name: "Use next bid" }).click();
  assert.equal(await bidder.getByLabel("Bid credits").inputValue(), "100");
  await bidder.getByRole("button", { name: "Place bid" }).click();
  await bidder.getByText(/^#\d+ · 100 CR$/).waitFor();
  await bidder.screenshot({
    path: "screenshots/mobile-ipl-room.png",
    fullPage: true,
  });
  await bidder
    .getByRole("cell", { name: "Demo Wicketkeeper", exact: true })
    .waitFor({ timeout: 45000 });
  await bidder.getByText("9,900 CR", { exact: true }).waitFor();
  assert.ok(
    await bidder.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  );
  console.log(
    "IPL room creation, franchise assignment, bidding, settlement, and mobile layout passed",
  );
} finally {
  await browser.close();
}
