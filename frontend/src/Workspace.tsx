import { IplPanel } from "./IplPanel";
import { RoomManagement, LotManagement } from "./RoomManagement";
import { RoomPanels, AutoBidPanel } from "./Panels";
import { useEffect, useRef, useState } from "react";
type Room = {
  id: string;
  title: string;
  mode: string;
  visibility: string;
  state: string;
  category?: string;
};
type Lot = {
  player_category?: string | null;
  player_stats?: string | null;
  paused_remaining_ms?: number | null;
  id: string;
  title: string;
  description: string;
  status: string;
  base_price: number;
  current_price: number | null;
  increment: number;
  deadline: string | null;
};
type Bid = {
  sequence: number;
  amount: number;
  bidder_id: string;
  created_at: string;
};
type Snapshot = {
  yourTeams: string[];
  teams: {
    id: string;
    name: string;
    purse: number;
    reserved: number;
    squad_size: number;
  }[];
  results: Record<
    string,
    { price: number; yours: boolean; team: string | null }[]
  >;
  bids: Record<string, Bid[]>;
  room: Room;
  lots: Lot[];
  role: string;
  serverTime: string;
  version: number;
};
function Countdown({ deadline, offset }: { deadline: string; offset: number }) {
  const [now, setNow] = useState(Date.now);
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 250);
    return () => clearInterval(timer);
  }, []);
  const remaining = Math.max(
    0,
    Math.ceil((Date.parse(deadline) - now - offset) / 1000),
  );
  return <h2 aria-label={remaining + " seconds remaining"}>{remaining}s</h2>;
}

type Request = (path: string, body?: unknown, method?: string) => Promise<any>;
export function Workspace({
  request,
  refreshWallet,
}: {
  request: Request;
  refreshWallet: () => Promise<void>;
}) {
  const [notice, setNotice] = useState("");
  const [playerCategory, setPlayerCategory] = useState("Batter");
  const [listLoaded, setListLoaded] = useState(false);
  const [loadError, setLoadError] = useState("");
  const reloadRoom = useRef<() => Promise<void>>(async () => {});
  const roomHeader = useRef<HTMLHeadingElement>(null);

  const [online, setOnline] = useState<number | null>(null);
  const [search, setSearch] = useState(""),
    [roomPassword, setRoomPassword] = useState(""),
    [filter, setFilter] = useState("IPL"),
    [sort, setSort] = useState("newest"),
    [categoryFilter, setCategoryFilter] = useState("ALL");
  const [rooms, setRooms] = useState<Room[]>([]),
    [id, setId] = useState(""),
    [snap, setSnap] = useState<Snapshot | null>(null),
    [title, setTitle] = useState(""),
    [visibility, setVisibility] = useState("PUBLIC"),
    [auctionMode, setAuctionMode] = useState("IPL"),
    [quantity, setQuantity] = useState(1),
    [invite, setInvite] = useState(
      () => new URLSearchParams(location.hash.slice(1)).get("invite") || "",
    ),
    [issued, setIssued] = useState(""),
    [lotTitle, setLotTitle] = useState(""),
    [amount, setAmount] = useState(""),
    [error, setError] = useState(""),
    [busy, setBusy] = useState(false),
    [offset, setOffset] = useState(0),
    [connected, setConnected] = useState(false),
    [privateId, setPrivateId] = useState(
      () => new URLSearchParams(location.hash.slice(1)).get("room") || "",
    ),
    [base, setBase] = useState(100),
    [reserve, setReserve] = useState(100),
    [increment, setIncrement] = useState(10),
    [duration, setDuration] = useState(60),
    [description, setDescription] = useState("");
  const activeLot = snap?.lots.find((l) => l.status === "LIVE");
  const orderedLots = snap
    ? [
        ...snap.lots.filter((l) => l.status === "LIVE"),
        ...snap.lots.filter((l) => l.status !== "LIVE"),
      ]
    : [];
  useEffect(() => setAmount(""), [activeLot?.id]);
  const visibleRooms = rooms
    .filter(
      (r) =>
        (categoryFilter === "ALL" ||
          (r.category || "General") === categoryFilter) &&
        (filter === "ALL" || r.mode === filter) &&
        (r.title + " " + r.mode)
          .toLowerCase()
          .includes(search.trim().toLowerCase()),
    )
    .sort((a, b) => (sort === "title" ? a.title.localeCompare(b.title) : 0));
  async function list() {
    try {
      setRooms(await request("/rooms"));
    } finally {
      setListLoaded(true);
    }
  }
  useEffect(() => {
    if (snap?.room.id) roomHeader.current?.focus();
  }, [snap?.room.id]);
  useEffect(() => {
    list().catch((e) => setError(String(e)));
  }, []);
  useEffect(() => {
    if (!id) return;
    setLoadError("");
    let active = true,
      running = false,
      pending = false;
    let socket: WebSocket | undefined;
    let retry: ReturnType<typeof setTimeout> | undefined;
    let delay = 500;
    async function load() {
      if (!active) return;
      if (running) {
        pending = true;
        return;
      }
      running = true;
      try {
        const s: Snapshot = await request("/rooms/" + id + "/snapshot");
        if (active) {
          setSnap(s);
          setLoadError("");
          request("/rooms/" + id + "/presence")
            .then((p) => {
              if (active) setOnline(p.online);
            })
            .catch(() => {
              if (active) setOnline(null);
            });
          setOffset(Date.parse(s.serverTime) - Date.now());
        }
      } catch (e) {
        if (active) setLoadError(e instanceof Error ? e.message : String(e));
      } finally {
        running = false;
        if (pending) {
          pending = false;
          void load();
        }
      }
    }
    function connect() {
      if (!active) return;
      const url = new URL("/ws", location.href);
      url.protocol = location.protocol === "https:" ? "wss:" : "ws:";
      url.searchParams.set("room", id);
      url.pathname = "/ws/stomp";
      url.search = "";
      socket = new WebSocket(url, ["v12.stomp"]);
      socket.onopen = () => {
        socket?.send(
          "CONNECT\naccept-version:1.2\nhost:" +
            location.host +
            "\nheart-beat:0,0\n\n\0",
        );
      };
      socket.onmessage = (event) => {
        for (const frame of String(event.data).split("\0")) {
          if (frame.startsWith("CONNECTED")) {
            socket?.send(
              "SUBSCRIBE\nid:room\ndestination:/topic/rooms/" +
                id +
                "\nack:auto\n\n\0",
            );
            socket?.send(
              "SUBSCRIBE\nid:notifications\ndestination:/user/queue/notifications\nack:auto\n\n\0",
            );
            if (active) {
              setConnected(true);
              delay = 500;
              void load();
            }
          } else if (frame.startsWith("MESSAGE")) {
            if (frame.includes("subscription:notifications")) {
              setNotice(
                "New auction notification — check your account notifications.",
              );
            }
            void load();
          } else if (frame.startsWith("ERROR")) socket?.close();
        }
      };
      socket.onclose = () => {
        if (active) {
          setConnected(false);
          retry = setTimeout(connect, delay);
          delay = Math.min(delay * 2, 15000);
        }
      };
      socket.onerror = () => socket?.close();
    }
    reloadRoom.current = load;
    void load();
    connect();
    const timer = setInterval(load, 5000);
    return () => {
      active = false;
      reloadRoom.current = async () => {};
      clearInterval(timer);
      clearTimeout(retry);
      socket?.close();
      setConnected(false);
    };
  }, [id]);
  async function act(fn: () => Promise<void>) {
    setBusy(true);
    setError("");
    try {
      await fn();
      await reloadRoom.current();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }
  async function join(room: string, spectator: boolean) {
    await request("/rooms/" + room + "/join", {
      inviteCode: invite || null,
      spectator,
      password: roomPassword || null,
    });
    if (room !== id) {
      setSnap(null);
      setIssued("");
      setNotice("");
      setAmount("");
      setOnline(null);
      setId(room);
    }
  }
  const displayMode = (mode: string) =>
    mode === "IPL"
      ? "IPL player auction"
      : mode === "ALL"
        ? "All modes"
        : mode
            .replaceAll("_", " ")
            .toLowerCase()
            .replace(/^./, (c) => c.toUpperCase());
  return (
    <div className="workspace">
      {error && (
        <p className="workspace-error" role="alert">
          {error}
        </p>
      )}
      {loadError && (
        <p className="workspace-error" role="alert">
          {loadError}
        </p>
      )}
      {id && !snap && !error && !loadError && (
        <p className="workspace-error" role="status">
          Opening room…
        </p>
      )}
      {!snap && (
        <>
          <article className="discovery">
            <p className="eyebrow">AUCTION LOBBY</p>
            <h2>{filter === "IPL" ? "IPL rooms" : "Discover auctions"}</h2>
            <p>Enter as a bidder or watch the auction as a spectator.</p>
            <div className="lobby-filters">
              <label>
                Search rooms
                <input
                  type="search"
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Search by room name"
                />
              </label>
              <label>
                Mode filter
                <select
                  value={filter}
                  onChange={(e) => setFilter(e.target.value)}
                >
                  {[
                    "ALL",
                    "ENGLISH",
                    "IPL",
                    "DUTCH",
                    "REVERSE",
                    "SEALED",
                    "VICKREY",
                    "SILENT",
                    "MULTI_UNIT",
                  ].map((m) => (
                    <option key={m} value={m}>
                      {displayMode(m)}
                    </option>
                  ))}
                </select>
              </label>
            </div>
            <details>
              <summary>Room filters and access</summary>
              <label>
                Room password
                <input
                  type="password"
                  value={roomPassword}
                  onChange={(e) => setRoomPassword(e.target.value)}
                />
              </label>
              <label>
                Category
                <select
                  value={categoryFilter}
                  onChange={(e) => setCategoryFilter(e.target.value)}
                >
                  {[
                    "ALL",
                    ...new Set(rooms.map((r) => r.category || "General")),
                  ].map((c) => (
                    <option key={c}>{c}</option>
                  ))}
                </select>
              </label>
              <label>
                Sort
                <select value={sort} onChange={(e) => setSort(e.target.value)}>
                  <option value="newest">Newest</option>
                  <option value="title">Title</option>
                </select>
              </label>
            </details>
            <button onClick={() => act(list)} disabled={busy}>
              Refresh rooms
            </button>
            <details open={privateId ? true : undefined}>
              <summary>Join a private room</summary>
              <label>
                Private invitation code
                <input
                  value={invite}
                  onChange={(e) => setInvite(e.target.value)}
                />
              </label>
              <label>
                Room ID for private invitation
                <input
                  value={privateId}
                  onChange={(e) => setPrivateId(e.target.value)}
                />
              </label>
              <button
                disabled={busy || !privateId}
                onClick={() => act(() => join(privateId, false))}
              >
                Join by ID
              </button>
            </details>
            {!listLoaded && <p role="status">Loading rooms…</p>}
            {listLoaded && visibleRooms.length === 0 && (
              <p className="empty-state">
                No matching rooms. Create an IPL room or change the filters to
                explore other auctions.
              </p>
            )}
            {visibleRooms.map((r) => (
              <div className="room-row" key={r.id}>
                <strong>{r.title}</strong>
                <span>
                  {displayMode(r.mode)} · {r.state}
                </span>
                <button
                  disabled={busy}
                  onClick={() => act(() => join(r.id, false))}
                >
                  Enter
                </button>
                <button
                  disabled={busy}
                  onClick={() => act(() => join(r.id, true))}
                >
                  Watch
                </button>
              </div>
            ))}
          </article>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              act(async () => {
                const r = await request("/rooms", {
                  title,
                  mode: auctionMode,
                  visibility,
                  participantLimit: 50,
                });
                setIssued(
                  r.inviteCode
                    ? location.origin +
                        "/#" +
                        new URLSearchParams({
                          room: r.id,
                          invite: r.inviteCode,
                        }).toString()
                    : "",
                );
                setSnap(null);
                setNotice("");
                setAmount("");
                setOnline(null);
                setId(r.id);
                setTitle("");
                await list();
              });
            }}
          >
            <h2>
              {auctionMode === "IPL"
                ? "Host an IPL auction"
                : "Host an auction"}
            </h2>
            <p>
              {auctionMode === "IPL"
                ? "Open a room, invite bidders, then set up the teams and player pool."
                : "Choose an auction format and open a room."}
            </p>
            <label>
              Room title
              <input
                required
                maxLength={160}
                value={title}
                onChange={(e) => setTitle(e.target.value)}
              />
            </label>
            <label>
              Mode
              <select
                value={auctionMode}
                onChange={(e) => setAuctionMode(e.target.value)}
              >
                {[
                  "ENGLISH",
                  "SILENT",
                  "SEALED",
                  "VICKREY",
                  "MULTI_UNIT",
                  "DUTCH",
                  "REVERSE",
                  "IPL",
                ].map((m) => (
                  <option key={m} value={m}>
                    {displayMode(m)}
                  </option>
                ))}
              </select>
            </label>
            <label>
              Visibility
              <select
                value={visibility}
                onChange={(e) => setVisibility(e.target.value)}
              >
                <option>PUBLIC</option>
                <option>PRIVATE</option>
              </select>
            </label>
            <button type="submit" disabled={busy}>
              {auctionMode === "IPL" ? "Create IPL room" : "Create room"}
            </button>
          </form>
        </>
      )}
      {snap && (
        <article className="live-room">
          <button
            type="button"
            className="back-to-lobby"
            disabled={busy}
            onClick={() => {
              setId("");
              setSnap(null);
              setIssued("");
              setLoadError("");
              setNotice("");
              setOnline(null);
              void act(list);
            }}
          >
            ← Back to lobby
          </button>
          <div className="room-header">
            <div>
              <p className="eyebrow">{displayMode(snap.room.mode)}</p>
              <h2 tabIndex={-1} ref={roomHeader}>
                {snap.room.title}
              </h2>
            </div>
            <div className="room-status">
              <span data-state={snap.room.state}>{snap.room.state}</span>
              <span>{connected ? "Live updates" : "Polling every 5s"}</span>
            </div>
          </div>
          {issued && (
            <label>
              Invitation link
              <input
                readOnly
                value={issued}
                onFocus={(e) => e.target.select()}
              />
            </label>
          )}
          {notice && (
            <p role="status">
              {notice}
              <button onClick={() => setNotice("")}>Dismiss</button>
            </p>
          )}
          <p>
            {snap.role === "OWNER"
              ? "Host"
              : snap.role === "BIDDER"
                ? "Bidder"
                : "Spectator"}
            {online === null ? "" : " · " + online + " online"}
          </p>
          {snap.room.mode === "IPL" && (
            <section className="team-board" aria-label="Team purses">
              <h3>Team purses</h3>
              {snap.teams.length === 0 && <p>No franchises assigned yet.</p>}
              <div className="team-grid">
                {snap.teams.map((t) => (
                  <div className="team-tile" key={t.id}>
                    <strong>{t.name}</strong>
                    {snap.yourTeams?.includes(t.id) && <small>Your team</small>}
                    <b>{t.purse.toLocaleString()} CR</b>
                    <span>
                      {t.squad_size} signed
                      {t.reserved > 0
                        ? " · " +
                          t.reserved.toLocaleString() +
                          " CR leading bid"
                        : ""}
                    </span>
                  </div>
                ))}
              </div>
            </section>
          )}
          {snap.room.mode === "IPL" &&
            snap.role === "OWNER" &&
            snap.room.state === "DRAFT" && (
              <p className="empty-state">
                Invite bidders, assign at least one franchise, and add your
                players before starting the auction.
              </p>
            )}
          {snap.role === "OWNER" && snap.room.state === "DRAFT" && (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                act(async () => {
                  await request("/rooms/" + id + "/lots", {
                    title: lotTitle,
                    description,
                    basePrice: base,
                    reserve,
                    increment,
                    quantity: snap.room.mode === "MULTI_UNIT" ? quantity : 1,
                    durationSeconds: duration,
                    playerCategory:
                      snap.room.mode === "IPL" ? playerCategory : undefined,
                  });
                  setLotTitle("");
                  setDescription("");
                });
              }}
            >
              <h3>{snap.room.mode === "IPL" ? "Add a player" : "Add a lot"}</h3>
              <label>
                {snap.room.mode === "IPL" ? "Player name" : "Lot title"}
                <input
                  required
                  maxLength={160}
                  value={lotTitle}
                  onChange={(e) => setLotTitle(e.target.value)}
                />
              </label>
              {snap.room.mode === "IPL" && (
                <label>
                  Playing role
                  <select
                    value={playerCategory}
                    onChange={(e) => setPlayerCategory(e.target.value)}
                  >
                    {["Batter", "Bowler", "All-rounder", "Wicketkeeper"].map(
                      (role) => (
                        <option key={role}>{role}</option>
                      ),
                    )}
                  </select>
                </label>
              )}
              <label>
                {snap.room.mode === "IPL" ? "Player notes" : "Description"}
                <textarea
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  maxLength={4000}
                />
              </label>
              {[
                {
                  label: "Base credits",
                  value: base,
                  set: setBase,
                  min: 1,
                  max: 1000000000000,
                },
                {
                  label: "Reserve credits",
                  value: reserve,
                  set: setReserve,
                  min: 0,
                  max: 1000000000000,
                },
                {
                  label: "Increment",
                  value: increment,
                  set: setIncrement,
                  min: 1,
                  max: 1000000000000,
                },
                {
                  label: "Duration seconds",
                  value: duration,
                  set: setDuration,
                  min: 10,
                  max: 86400,
                },
              ].map((f) => (
                <label key={f.label}>
                  {f.label}
                  <input
                    type="number"
                    required
                    min={f.min}
                    max={f.max}
                    step={1}
                    value={f.value}
                    onChange={(e) => f.set(Number(e.target.value))}
                  />
                </label>
              ))}
              {snap.room.mode === "MULTI_UNIT" && (
                <label>
                  Units
                  <input
                    type="number"
                    min={1}
                    max={1000}
                    value={quantity}
                    onChange={(e) => setQuantity(Number(e.target.value))}
                  />
                </label>
              )}
              <button type="submit" disabled={busy}>
                {snap.room.mode === "IPL" ? "Add player" : "Add lot"}
              </button>
            </form>
          )}
          {snap.role === "OWNER" && (
            <div>
              {(snap.room.state === "LIVE"
                ? ["pause", "cancel", "close"]
                : snap.room.state === "PAUSED"
                  ? ["resume", "cancel"]
                  : snap.room.state === "DRAFT"
                    ? ["cancel", "close"]
                    : []
              )
                .filter(
                  (a) =>
                    a !== "pause" ||
                    ["ENGLISH", "SILENT", "IPL", "REVERSE"].includes(
                      snap.room.mode,
                    ),
                )
                .map((a) => (
                  <button
                    key={a}
                    disabled={busy}
                    onClick={() => {
                      if (
                        a === "cancel" &&
                        !window.confirm(
                          "Cancel remaining lots and release reserved credits?",
                        )
                      )
                        return;
                      act(async () => {
                        await request("/rooms/" + id + "/lifecycle/" + a, {});
                      });
                    }}
                  >
                    {a}
                  </button>
                ))}
            </div>
          )}
          {activeLot ? (
            <h3 className="queue-heading">At the auction table</h3>
          ) : (
            <h3 className="queue-heading">
              {snap.room.mode === "IPL" ? "Player pool" : "Lots"}
            </h3>
          )}
          {orderedLots.length === 0 && (
            <p className="empty-state">
              {snap.room.mode === "IPL"
                ? "No players added yet."
                : "No lots added yet."}
            </p>
          )}
          {orderedLots.map((l) => {
            const lastBid = snap.bids?.[l.id]?.[0];
            const nextBid = lastBid
              ? lastBid.amount + l.increment
              : l.base_price;
            return (
              <article className="lot-card" data-status={l.status} key={l.id}>
                <p className="eyebrow">
                  {l.status === "LIVE" ? "ON THE BLOCK" : l.status}
                  {l.player_category ? " · " + l.player_category : ""}
                </p>
                <h3>{l.title}</h3>
                {l.description && <p>{l.description}</p>}
                {l.player_stats && <p>{l.player_stats}</p>}
                <p>
                  {["SEALED", "VICKREY", "MULTI_UNIT"].includes(
                    snap.room.mode,
                  ) && l.status === "LIVE"
                    ? "Private offers"
                    : (l.current_price ?? l.base_price) + " CR"}
                </p>
                {snap.room.state === "PAUSED" &&
                  l.paused_remaining_ms != null && (
                    <p>
                      Paused · {Math.ceil(l.paused_remaining_ms / 1000)}s
                      remaining
                    </p>
                  )}
                {l.status === "LIVE" &&
                  l.deadline &&
                  snap.room.state === "LIVE" && (
                    <Countdown deadline={l.deadline} offset={offset} />
                  )}
                {snap.role === "OWNER" &&
                  l.status === "QUEUED" &&
                  ["DRAFT", "LOBBY", "LIVE"].includes(snap.room.state) && (
                    <button
                      disabled={
                        busy ||
                        !!activeLot ||
                        (snap.room.mode === "IPL" &&
                          (!l.player_category || !snap.teams.length))
                      }
                      onClick={() =>
                        act(async () => {
                          await request(
                            "/rooms/" + id + "/lots/" + l.id + "/start",
                            {},
                          );
                        })
                      }
                    >
                      {snap.room.mode === "IPL" ? "Start bidding" : "Start lot"}
                    </button>
                  )}
                {snap.role === "BIDDER" &&
                  snap.room.mode === "IPL" &&
                  !snap.yourTeams?.length &&
                  l.status === "LIVE" && (
                    <p>Ask the host to assign your franchise before bidding.</p>
                  )}
                {snap.role === "BIDDER" &&
                  snap.room.state === "LIVE" &&
                  l.status === "LIVE" &&
                  (snap.room.mode !== "IPL" || !!snap.yourTeams?.length) && (
                    <form
                      onSubmit={(e) => {
                        e.preventDefault();
                        act(async () => {
                          await request(
                            "/rooms/" + id + "/lots/" + l.id + "/bids",
                            {
                              requestId: crypto.randomUUID(),
                              amount:
                                snap.room.mode === "DUTCH"
                                  ? l.current_price
                                  : Number(amount),
                            },
                          );
                          setAmount("");
                          await refreshWallet();
                        });
                      }}
                    >
                      {snap.room.mode !== "DUTCH" && (
                        <label>
                          Bid credits
                          <input
                            type="number"
                            min={snap.room.mode === "IPL" ? nextBid : 1}
                            max={1000000000000}
                            step={1}
                            required
                            value={amount}
                            onChange={(e) => setAmount(e.target.value)}
                          />
                        </label>
                      )}
                      {snap.room.mode === "IPL" && (
                        <button
                          type="button"
                          disabled={busy}
                          onClick={() => setAmount(String(nextBid))}
                        >
                          Use next bid
                        </button>
                      )}
                      <button type="submit" disabled={busy}>
                        {snap.room.mode === "DUTCH"
                          ? "Accept current price"
                          : "Place bid"}
                      </button>
                    </form>
                  )}
                {snap.role === "BIDDER" &&
                  ["ENGLISH", "SILENT"].includes(snap.room.mode) &&
                  ["QUEUED", "LIVE"].includes(l.status) && (
                    <AutoBidPanel
                      request={request}
                      path={"/rooms/" + id + "/lots/" + l.id + "/auto-bid"}
                    />
                  )}
                {snap.results?.[l.id] && (
                  <div>
                    <h4>Settlement</h4>
                    {snap.results[l.id].length === 0 ? (
                      <p>No qualifying winner</p>
                    ) : (
                      snap.results[l.id].map((w, i) => (
                        <p key={i}>
                          {w.team ?? (w.yours ? "You won" : "Winning purchase")}{" "}
                          · {w.price.toLocaleString()} CR
                        </p>
                      ))
                    )}
                  </div>
                )}
                {(snap.bids?.[l.id] ?? []).length > 0 && (
                  <div>
                    <h4>Recent bids</h4>
                    {snap.bids[l.id].map((b) => (
                      <p key={b.sequence}>
                        #{b.sequence} · {b.amount.toLocaleString()} CR
                      </p>
                    ))}
                  </div>
                )}
                <details>
                  <summary>
                    {snap.room.mode === "IPL"
                      ? "Player options"
                      : "Lot options"}
                  </summary>
                  <LotManagement
                    request={request}
                    room={id}
                    lot={l}
                    owner={snap.role === "OWNER"}
                    state={snap.room.state}
                  />
                </details>
              </article>
            );
          })}
          {snap.room.mode === "IPL" && (
            <IplPanel
              key={id}
              request={request}
              room={id}
              owner={snap.role === "OWNER"}
              state={snap.room.state}
              lots={snap.lots}
              squadRevision={
                snap.lots.filter((l) => l.status === "SOLD").length
              }
              onChange={() => reloadRoom.current()}
            />
          )}
          <details>
            <summary>Room tools</summary>
            <RoomManagement
              key={"manage" + id}
              request={request}
              room={id}
              owner={snap.role === "OWNER"}
              state={snap.room.state}
              title={snap.room.title}
            />
            <RoomPanels
              key={id}
              request={request}
              room={id}
              role={snap.role}
              mode={snap.room.mode}
              state={snap.room.state}
            />
          </details>
        </article>
      )}
    </div>
  );
}
