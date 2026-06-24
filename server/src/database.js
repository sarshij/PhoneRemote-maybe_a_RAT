const Database = require("better-sqlite3");
const path = require("path");
const fs = require("fs");
const config = require("./config");

function initDatabase() {
  fs.mkdirSync(path.dirname(config.dbPath), { recursive: true });
  const db = new Database(config.dbPath);
  db.pragma("journal_mode = WAL");
  db.pragma("foreign_keys = ON");

  db.exec(`
    CREATE TABLE IF NOT EXISTS devices (
      id TEXT PRIMARY KEY,
      name TEXT NOT NULL DEFAULT 'Unknown',
      token_hash TEXT NOT NULL,
      model TEXT DEFAULT '',
      android_version TEXT DEFAULT '',
      created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
      last_seen DATETIME
    );

    CREATE TABLE IF NOT EXISTS sessions (
      id TEXT PRIMARY KEY,
      device_id TEXT REFERENCES devices(id),
      browser_id TEXT,
      started_at DATETIME DEFAULT CURRENT_TIMESTAMP
    );
  `);

  return db;
}

class DeviceStore {
  constructor(db) {
    this.db = db;
  }

  registerDevice(id, name, tokenHash) {
    const stmt = this.db.prepare(`
      INSERT OR REPLACE INTO devices (id, name, token_hash, created_at, last_seen)
      VALUES (?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
    `);
    stmt.run(id, name, tokenHash);
  }

  getDevice(id) {
    return this.db.prepare("SELECT * FROM devices WHERE id = ?").get(id);
  }

  getDeviceByTokenHash(tokenHash) {
    return this.db.prepare("SELECT * FROM devices WHERE token_hash = ?").get(tokenHash);
  }

  getAllDevices() {
    return this.db.prepare("SELECT * FROM devices ORDER BY last_seen DESC").all();
  }

  updateLastSeen(id) {
    this.db.prepare("UPDATE devices SET last_seen = CURRENT_TIMESTAMP WHERE id = ?").run(id);
  }

  updateDeviceInfo(id, model, androidVersion) {
    this.db.prepare("UPDATE devices SET model = ?, android_version = ? WHERE id = ?").run(model, androidVersion, id);
  }

  deleteDevice(id) {
    this.db.prepare("DELETE FROM devices WHERE id = ?").run(id);
  }

  createSession(id, deviceId, browserId) {
    this.db.prepare(`
      INSERT INTO sessions (id, device_id, browser_id, started_at)
      VALUES (?, ?, ?, CURRENT_TIMESTAMP)
    `).run(id, deviceId, browserId);
  }

  endSession(sessionId) {
    this.db.prepare("DELETE FROM sessions WHERE id = ?").run(sessionId);
  }

  getActiveSessions() {
    return this.db.prepare("SELECT * FROM sessions").all();
  }
}

const db = initDatabase();
const deviceStore = new DeviceStore(db);

module.exports = { db, deviceStore };
