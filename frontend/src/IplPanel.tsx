import { useEffect, useState, type FormEvent } from "react";

type SquadPlayer = {
  team: string;
  player: string;
  category: string;
  price: number;
};
type Member = { id: string; email: string; role: string };
type Props = {
  request: (path: string, body?: unknown) => Promise<any>;
  room: string;
  owner: boolean;
  state: string;
  lots: { id: string; title: string }[];
  squadRevision: number;
  onChange: () => Promise<void>;
};

export function IplPanel({
  request,
  room,
  owner,
  state,
  lots,
  squadRevision,
  onChange,
}: Props) {
  const root = "/rooms/" + room;
  const setup = owner && state === "DRAFT";
  const [squads, setSquads] = useState<SquadPlayer[]>([]);
  const [members, setMembers] = useState<Member[]>([]);
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let current = true;
    request(root + "/squads")
      .then((rows) => {
        if (current) setSquads(rows);
      })
      .catch(() => {
        if (current) setError("Squads could not be loaded.");
      });
    return () => {
      current = false;
    };
  }, [root, request, squadRevision]);

  async function loadMembers() {
    setMembers(await request(root + "/manage/participants"));
  }

  async function act(action: () => Promise<unknown>, confirmation: string) {
    setBusy(true);
    setMessage("");
    setError("");
    try {
      await action();
      setMessage(confirmation);
      await onChange();
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : String(failure));
    } finally {
      setBusy(false);
    }
  }

  function submit(
    event: FormEvent<HTMLFormElement>,
    action: (data: FormData) => Promise<unknown>,
    confirmation: string,
  ) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    void act(() => action(data), confirmation);
  }

  const bidders = members.filter((member) => member.role === "BIDDER");

  return (
    <section className="franchise-panel">
      {setup && (
        <>
          <h3>Franchise setup</h3>
          <button
            type="button"
            disabled={busy}
            onClick={() => void act(loadMembers, "Bidder list refreshed.")}
          >
            Load bidders
          </button>
          <form
            onSubmit={(event) =>
              submit(
                event,
                (data) =>
                  request(root + "/teams", {
                    ownerId: data.get("ownerId"),
                    name: data.get("name"),
                    purse: Number(data.get("purse")),
                  }),
                "Franchise assigned.",
              )
            }
          >
            <label>
              Team owner
              <select name="ownerId" required defaultValue="">
                <option value="">Choose a joined bidder</option>
                {bidders.map((member) => (
                  <option key={member.id} value={member.id}>
                    {member.email}
                  </option>
                ))}
              </select>
            </label>
            <label>
              Franchise name
              <input
                name="name"
                required
                maxLength={100}
                placeholder="e.g. Mumbai Indians"
              />
            </label>
            <label>
              Starting purse (CR)
              <input
                name="purse"
                type="number"
                required
                min={1}
                max={1000000000000}
                defaultValue={10000}
              />
            </label>
            <button disabled={busy || bidders.length === 0}>
              Assign franchise
            </button>
            {bidders.length === 0 && (
              <small>
                Ask participants to enter as bidders, then load the bidder list.
              </small>
            )}
          </form>
          <details>
            <summary>Player metadata and squad rules</summary>
            <form
              onSubmit={(event) =>
                submit(
                  event,
                  async (data) => {
                    const lotId = data.get("lotId");
                    await request(root + "/players", {
                      lotId,
                      category: data.get("category"),
                    });
                    const stats = String(data.get("stats")).trim();
                    if (stats)
                      await request(root + "/ipl/players/" + lotId + "/stats", {
                        text: stats,
                      });
                  },
                  "Player details saved.",
                )
              }
            >
              <label>
                Player
                <select required name="lotId" defaultValue="">
                  <option value="">Choose a player</option>
                  {lots.map((lot) => (
                    <option key={lot.id} value={lot.id}>
                      {lot.title}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Playing role or category
                <input name="category" required maxLength={60} />
              </label>
              <label>
                Statistics
                <textarea name="stats" maxLength={2000} />
              </label>
              <button disabled={busy || lots.length === 0}>
                Save player details
              </button>
            </form>
            <form
              onSubmit={(event) =>
                submit(
                  event,
                  (data) =>
                    request(root + "/ipl/rules", {
                      minimum: Number(data.get("minimum")),
                      maximum: Number(data.get("maximum")),
                      acceleratedSeconds: Number(data.get("seconds")),
                    }),
                  "Squad rules saved.",
                )
              }
            >
              <label>
                Minimum squad size
                <input
                  name="minimum"
                  type="number"
                  min={0}
                  max={100}
                  required
                  defaultValue={0}
                />
              </label>
              <label>
                Maximum squad size
                <input
                  name="maximum"
                  type="number"
                  min={1}
                  max={100}
                  required
                  defaultValue={25}
                />
              </label>
              <label>
                Re-auction timer (seconds)
                <input
                  name="seconds"
                  type="number"
                  min={0}
                  max={86400}
                  required
                  defaultValue={0}
                />
              </label>
              <small>
                Use 0 for the player’s original timer, or 10 seconds and up.
              </small>
              <button disabled={busy}>Save squad rules</button>
            </form>
            <form
              onSubmit={(event) =>
                submit(
                  event,
                  (data) =>
                    request(root + "/squads/limits", {
                      category: data.get("category"),
                      maxPlayers: Number(data.get("limit")),
                    }),
                  "Category limit saved.",
                )
              }
            >
              <label>
                Category
                <input name="category" required maxLength={60} />
              </label>
              <label>
                Maximum players in category
                <input
                  name="limit"
                  type="number"
                  min={1}
                  max={100}
                  required
                  defaultValue={3}
                />
              </label>
              <button disabled={busy}>Save category limit</button>
            </form>
          </details>
        </>
      )}
      <h3>Squads</h3>
      {squads.length === 0 ? (
        <p>No players signed yet.</p>
      ) : (
        <div className="panel-table">
          <table>
            <thead>
              <tr>
                <th>Franchise</th>
                <th>Player</th>
                <th>Role</th>
                <th>Winning bid</th>
              </tr>
            </thead>
            <tbody>
              {squads.map((row) => (
                <tr key={JSON.stringify(row)}>
                  <td>{row.team}</td>
                  <td>{row.player}</td>
                  <td>{row.category}</td>
                  <td>{row.price.toLocaleString()} CR</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {message && <p role="status">{message}</p>}
      {error && <p role="alert">{error}</p>}
    </section>
  );
}
