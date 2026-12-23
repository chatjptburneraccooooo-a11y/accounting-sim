// ===== RIGHT / WRONG TEXT - change the words here =====
const MESSAGES = { correct: "it's correct", wrong: "it's wrong" };
const CHAPTERS = ["Intro & Statements", "Information Systems", "Accrual Accounting", "Statement Analysis",
  "Cash & Investments", "Revenue & Receivables", "Inventory", "PPE & Intangibles", "Liabilities",
  "Shareholders' Equity", "Cash Flow"];
const screen_ = document.getElementById("screen");
let total = 0, answered = 0, list = [], pos = 0;  // memory only, nothing is saved
const seen = new Set();                          // avoids repeats while this page is open
const quota = document.getElementById("quota");
const seenList = () => [...seen].slice(-300).join(",");
let status = null;
function drawStatus() {
  if (!status) return;
  const mins = Math.max(0, Math.ceil((status.restock - Date.now()) / 60000));
  const time = new Date(status.restock).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
  quota.textContent = `New questions left today: about ${status.left}. ` +
    `Restocks at ${time} (in ${Math.floor(mins / 60)}h ${mins % 60}m).`;
}
async function updateStatus() {
  try {
    status = await (await fetch("/api/status?seen=" + seenList())).json();
    drawStatus();
  } catch (e) { /* keep the last message */ }
}
setInterval(updateStatus, 60000);
let game = 0;                                    // changes on reset so late replies are ignored
const homeBtn = document.getElementById("homeBtn");
const progress = document.getElementById("progress");
homeBtn.onclick = home;
const esc = s => String(s).replace(/[&<>"]/g, c => "&#" + c.charCodeAt(0) + ";");
const button = (label, action) => {
  const b = document.createElement("button");
  b.textContent = label; b.onclick = action; screen_.appendChild(b); return b;
};
function home() {
  game++; total = 0; answered = 0; list = []; pos = 0;  // nothing is kept
  homeBtn.hidden = true; progress.textContent = "";
  screen_.innerHTML = '<h1 class="bubble"><img class="logo" src="logo.svg" alt="">Accountant Simulator</h1>';
  button("Start", menu);
}
function menu() {
  homeBtn.hidden = false; progress.textContent = "";
  screen_.innerHTML = `<h2>Choose a chapter</h2><p>Score so far: ${total}</p>`;
  updateStatus();
  CHAPTERS.forEach((name, i) => button(`${i + 1}. ${name}`, () => openChapter(i + 1)));
  screen_.appendChild(document.createElement("hr"));
  button("End game", end);
}
async function openChapter(ch) {
  const current = ++game;                        // cancels any older loading
  homeBtn.hidden = false; progress.textContent = "";
  screen_.innerHTML = "<p>Preparing your questions...</p>";
  try {
    const data = await (await fetch(`/api/questions?ch=${ch}&seen=${seenList()}`)).json();
    if (current !== game) return;
    list = data; pos = 0; show();
  } catch (e) {
    if (current !== game) return;
    screen_.innerHTML = "<p>Could not reach the server.</p>";
    button("Back", menu);
  }
}
function show() {
  const q = list[pos], current = game;
  progress.textContent = `Question ${pos + 1} of ${list.length}`;
  seen.add(q.id); updateStatus();
  let form = "";
  if (q.type === "C")
    form = q.options.map((o, i) =>
      `<p><label><input type="radio" name="c" value="${"abcd"[i]}"> ${esc(o)}</label></p>`).join("");
  if (q.type === "J") {
    const opts = "<option value=''></option>" + q.options.map(a => `<option>${esc(a)}</option>`).join("");
    const row = `<tr class="line"><td><select>${opts}</select></td><td><input type="text" class="dr"></td><td><input type="text" class="cr"></td></tr>`;
    form = `<h3>Journal Entry</h3><table><tr><th>Account</th><th>Debits</th><th>Credits</th></tr>${row.repeat(4)}</table>`;
  }
  if (q.type === "S")
    form = "<table><tr><th>Line item</th><th>Amount</th></tr>" +
      q.options.map(o => `<tr><td>${esc(o)}</td><td><input type="text" class="amt"></td></tr>`).join("") + "</table>";
  screen_.innerHTML = `<div class="card"><b>Level ${q.level}</b><p>${esc(q.prompt)}</p>${form}<div id="result"></div></div>`;
  const submit = button("Save and check", async () => {
    let reply = "";
    if (q.type === "C") reply = document.querySelector("input[name=c]:checked")?.value || "";
    if (q.type === "S") reply = [...document.querySelectorAll(".amt")].map(x => x.value.replace(/;/g, "")).join(";");
    if (q.type === "J")
      reply = [...document.querySelectorAll(".line")].flatMap(r => {
        const acct = r.querySelector("select").value;
        return ["dr", "cr"].map(side => {
          const v = r.querySelector("." + side).value.trim();
          return acct && v ? `${side === "dr" ? "D" : "C"}:${acct}:${v}` : null;
        }).filter(Boolean);
      }).join(";");
    if (!reply.replace(/;/g, "")) return alert("Enter an answer first.");
    submit.disabled = true;
    const r = await (await fetch(`/api/check?token=${q.token}&a=${encodeURIComponent(reply)}`)).json();
    if (current !== game) return;
    total += r.score; answered++;
    // ===== RIGHT / WRONG TEXT is printed here =====
    document.getElementById("result").innerHTML = r.score === 100
      ? `<p class="correct">${MESSAGES.correct}</p><p>Score: 100/100</p>`
      : `<p class="wrong">${MESSAGES.wrong}</p><p>Score: ${r.score}/100</p><b>Correct steps:</b><ol>${
          r.steps.split("~").map(s => `<li>${esc(s)}</li>`).join("")}</ol>`;
    button(pos + 1 < list.length ? "Next level" : "Chapter menu",
      () => { if (++pos < list.length) show(); else menu(); });
  });
  button("Quit to menu", menu);
}
function end() {
  progress.textContent = "";
  const avg = answered ? Math.round(total / answered) : 0;
  screen_.innerHTML = `<h1 class="bubble">Game Over</h1><h2>Total score: ${total} / ${answered * 100}</h2><p>Average: ${avg}/100</p>`;
  button("Play again", home);
}
home();
