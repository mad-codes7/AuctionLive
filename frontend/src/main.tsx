import React, { useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import "./styles.css";
import { AccountSettings } from "./AccountSettings";
import { AccountPanels } from "./Panels";
import { Workspace } from "./Workspace";
type Wallet = { balance: number; reserved: number; available: number };
async function request(path: string, body?: unknown, method?: string) {
  const options: RequestInit = { credentials: "same-origin" };
  if (body !== undefined || method === "DELETE") {
    const csrf = await fetch("/api/v1/auth/csrf", {
      credentials: "same-origin",
    });
    if (!csrf.ok) throw Error("Security token unavailable");
    const t = await csrf.json();
    options.method = method ?? "POST";
    options.headers = {
      "Content-Type": "application/json",
      [t.headerName]: t.token,
    };
    if (body !== undefined) options.body = JSON.stringify(body);
  }
  const r = await fetch("/api/v1" + path, options);
  if (!r.ok) {
    const detail = r.headers.get("content-type")?.includes("json")
      ? await r.json().catch(() => null)
      : null;
    const fallback =
      r.status === 503
        ? "Service temporarily unavailable. Please try again later."
        : r.status === 429
          ? "Too many attempts. Please try again later."
          : "Request failed (" + r.status + ")";
    throw Object.assign(Error(detail?.message || fallback), {
      status: r.status,
    });
  }
  const text = await r.text();
  return text ? JSON.parse(text) : null;
}
function App() {
  const [email, setEmail] = useState(""),
    [password, setPassword] = useState(""),
    [user, setUser] = useState(""),
    [wallet, setWallet] = useState<Wallet | null>(null),
    [mode, setMode] = useState("login"),
    [error, setError] = useState(""),
    [busy, setBusy] = useState(false),
    [dark, setDark] = useState(
      () => localStorage.getItem("auction-theme") !== "minimal",
    );
  const [page, setPage] = useState("auctions");
  const [notice, setNotice] = useState("");
  async function refresh() {
    const me = await request("/me");
    setUser(me.email);
    setWallet(await request("/wallet"));
  }
  useEffect(() => {
    localStorage.setItem("auction-theme", dark ? "obsidian" : "minimal");
  }, [dark]);
  useEffect(() => {
    refresh().catch(() => {});
  }, []);
  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError("");
    setNotice("");
    try {
      if (mode === "register") {
        await request("/auth/register", { email, password });
        await request("/auth/login", { email, password });
        await refresh();
        setPassword("");
        setMode("login");
        setNotice("Account created. You are now signed in.");
        return;
      }
      await request("/auth/login", { email, password });
      await refresh();
      setPassword("");
      setNotice("");
    } catch (e) {
      if (
        mode === "register" &&
        e instanceof Error &&
        "status" in e &&
        e.status === 409
      ) {
        setMode("login");
        setPassword("");
        setNotice("An account with this email already exists. Please sign in.");
        setError("");
      } else {
        setError(e instanceof Error ? e.message : "Request failed");
      }
    } finally {
      setBusy(false);
    }
  }
  async function logout() {
    try {
      await request("/auth/logout", {});
      setUser("");
      setWallet(null);
      setError("");
      setNotice("");
      setPage("auctions");
      setPassword("");
    } catch {
      setError("Logout failed. Try again.");
    }
  }
  const authForm = (
    <form onSubmit={submit}>
      <h2>{mode === "login" ? "Sign in" : "Create account"}</h2>
      <label>
        Email
        <input
          type="email"
          required
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          autoComplete="email"
        />
      </label>
      <label>
        Password
        <input
          type="password"
          required
          minLength={10}
          maxLength={72}
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          autoComplete={mode === "login" ? "current-password" : "new-password"}
        />
      </label>
      {mode === "register" && <small>Use at least 10 characters.</small>}
      <button disabled={busy} type="submit">
        {busy ? "Please wait…" : mode === "login" ? "Sign in" : "Register"}
      </button>
      <button
        type="button"
        onClick={() => {
          setMode(mode === "login" ? "register" : "login");
          setError("");
        }}
      >
        {mode === "login" ? "Create account" : "Back to sign in"}
      </button>
      {notice && <p role="status">{notice}</p>}
      {error && <p role="alert">{error}</p>}
    </form>
  );
  return (
    <main
      className={user ? "app-shell" : "auth-shell"}
      data-theme={dark ? "obsidian" : "minimal"}
    >
      <header className="topbar">
        <strong className="brand">
          Auction<span>Live</span>
        </strong>
        <nav>
          <button aria-label="Switch theme" onClick={() => setDark((v) => !v)}>
            {dark ? "Light theme" : "Dark theme"}
          </button>
          {user && <button onClick={logout}>Sign out</button>}
        </nav>
      </header>
      <section className="page-content">
        {user ? (
          <>
            <div className="app-heading">
              <h1>Auctions</h1>
              <p className="account-email">{user}</p>
            </div>
            <nav className="page-nav" aria-label="Workspace navigation">
              {["auctions", "account", "settings"].map((t) => (
                <button
                  key={t}
                  aria-pressed={page === t}
                  onClick={() => {
                    setPage(t);
                    if (t === "account")
                      void request("/wallet")
                        .then(setWallet)
                        .catch(() => setWallet(null));
                  }}
                >
                  {t === "auctions"
                    ? "Auction rooms"
                    : t === "account"
                      ? "Account activity"
                      : "Settings"}
                </button>
              ))}
            </nav>
            {notice && <p role="status">{notice}</p>}
            {error && <p role="alert">{error}</p>}
            {page === "settings" && (
              <AccountSettings
                request={request}
                email={user}
                signedOut={() => {
                  setUser("");
                  setWallet(null);
                  setMode("login");
                  setPage("auctions");
                  setNotice("");
                  setPassword("");
                }}
              />
            )}
            <div hidden={page !== "account"}>
              <article className="wallet-card">
                <h2>Virtual wallet</h2>
                {wallet ? (
                  <>
                    <strong>
                      {wallet.available.toLocaleString()} CR available
                    </strong>
                    <p>
                      Balance {wallet.balance.toLocaleString()} CR · Reserved{" "}
                      {wallet.reserved.toLocaleString()} CR
                    </p>
                  </>
                ) : (
                  <p>Wallet unavailable</p>
                )}
              </article>
              <AccountPanels request={request} />
            </div>
            <div hidden={page !== "auctions"}>
              <Workspace request={request} refreshWallet={refresh} />
            </div>
          </>
        ) : (
          <div className="auth-layout">
            <div className="auction-hero">
              <p className="eyebrow">CRICKET · LIVE BIDDING</p>
              <h1>IPL player auction</h1>
              <p>
                Take a franchise to the auction table. Bid for players, manage
                your team purse, and build a squad in real time.
              </p>
              <dl className="hero-details">
                <div>
                  <dt>Currency</dt>
                  <dd>Virtual credits</dd>
                </div>
                <div>
                  <dt>Room access</dt>
                  <dd>Bid or spectate</dd>
                </div>
              </dl>
            </div>
            {authForm}
          </div>
        )}
      </section>
    </main>
  );
}
createRoot(document.getElementById("root")!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>,
);
