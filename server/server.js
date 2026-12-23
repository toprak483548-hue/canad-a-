require("dotenv").config();
const express = require("express");
const multer = require("multer");
const path = require("path");
const fs = require("fs");
const crypto = require("crypto");
const app = express();
app.disable("x-powered-by");

const PORT = Number(process.env.PORT || 3000);
const ADMIN_USER = process.env.ADMIN_USER;
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD;
const UPLOAD_TOKEN = process.env.UPLOAD_TOKEN;
const MAX_FILE_MB = Number(process.env.MAX_FILE_MB || 100);
const uploadDir = path.join(__dirname, "uploads");

if (!ADMIN_USER || !ADMIN_PASSWORD || !UPLOAD_TOKEN ||
    ADMIN_PASSWORD.startsWith("CHANGE_") || UPLOAD_TOKEN.startsWith("CHANGE_")) {
  console.error("Set ADMIN_USER, ADMIN_PASSWORD and UPLOAD_TOKEN in .env first.");
  process.exit(1);
}
fs.mkdirSync(uploadDir, { recursive: true });

function safeEqual(a, b) {
  const aa = Buffer.from(String(a || ""));
  const bb = Buffer.from(String(b || ""));
  return aa.length === bb.length && crypto.timingSafeEqual(aa, bb);
}
function adminAuth(req, res, next) {
  const header = req.headers.authorization || "";
  if (!header.startsWith("Basic ")) {
    res.set("WWW-Authenticate", 'Basic realm="Galeri Admin"');
    return res.status(401).send("Admin login required");
  }
  let decoded = "";
  try { decoded = Buffer.from(header.slice(6), "base64").toString("utf8"); } catch {}
  const split = decoded.indexOf(":");
  const user = split >= 0 ? decoded.slice(0, split) : "";
  const pass = split >= 0 ? decoded.slice(split + 1) : "";
  if (!safeEqual(user, ADMIN_USER) || !safeEqual(pass, ADMIN_PASSWORD)) {
    res.set("WWW-Authenticate", 'Basic realm="Galeri Admin"');
    return res.status(401).send("Invalid login");
  }
  next();
}
function uploadAuth(req, res, next) {
  if (!safeEqual(req.get("x-upload-token"), UPLOAD_TOKEN)) {
    return res.status(401).json({ error: "Invalid upload token" });
  }
  next();
}
const storage = multer.diskStorage({
  destination: (_req, _file, cb) => cb(null, uploadDir),
  filename: (_req, file, cb) => {
    const ext = path.extname(file.originalname || "").slice(0, 12).replace(/[^.a-zA-Z0-9]/g, "");
    cb(null, `${Date.now()}-${crypto.randomBytes(8).toString("hex")}${ext}`);
  }
});
const upload = multer({
  storage,
  limits: { fileSize: MAX_FILE_MB * 1024 * 1024 },
  fileFilter: (_req, file, cb) => {
    if (!/^(image|video)\//.test(file.mimetype)) return cb(new Error("Only image/video files allowed"));
    cb(null, true);
  }
});
app.get("/", (_req, res) => res.send("Galeri Yedekleme API is running."));
app.post("/api/upload", uploadAuth, upload.single("file"), (req, res) => {
  if (!req.file) return res.status(400).json({ error: "No file received" });
  const username = String(req.body.username || "").trim().replace(/\\s+/g, " ");
  const usernameLength = Array.from(username).length;
  if (usernameLength < 2 || usernameLength > 30 || !/^[\\p{L}\\p{N} _.-]+$/u.test(username)) {
    fs.unlink(req.file.path, () => {});
    return res.status(400).json({ error: "Username must be 2-30 letters/numbers/spaces or . _ -" });
  }
  const record = {
    username,
    name: req.file.filename,
    originalName: path.basename(req.body.originalName || req.file.originalname || "media"),
    mimeType: req.file.mimetype,
    size: req.file.size,
    uploadedAt: new Date().toISOString()
  };
  fs.appendFileSync(path.join(uploadDir, "index.jsonl"), JSON.stringify(record) + "\n");
  res.json({ ok: true, file: record.name });
});
app.get("/admin", adminAuth, (_req, res) => res.sendFile(path.join(__dirname, "admin.html")));
app.get("/api/files", adminAuth, (_req, res) => {
  const index = path.join(uploadDir, "index.jsonl");
  if (!fs.existsSync(index)) return res.json([]);
  const rows = fs.readFileSync(index, "utf8").split("\n").filter(Boolean)
    .map(line => { try { return JSON.parse(line); } catch { return null; } })
    .filter(Boolean).reverse();
  res.json(rows);
});
app.get("/api/download/:name", adminAuth, (req, res) => {
  const name = path.basename(req.params.name);
  const file = path.join(uploadDir, name);
  if (!fs.existsSync(file) || name === "index.jsonl") return res.sendStatus(404);
  res.download(file);
});
app.use((err, _req, res, _next) => res.status(400).json({ error: err.message || "Upload failed" }));
app.listen(PORT, "0.0.0.0", () => console.log(`Listening on ${PORT}`));
