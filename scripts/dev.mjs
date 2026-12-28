import { spawn } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const windows = process.platform === "win32";

loadEnv(resolve(root, ".env"));

if (!process.env.JAVA_HOME && existsSync("C:\\Program Files\\Java\\jdk-17.0.2")) {
  process.env.JAVA_HOME = "C:\\Program Files\\Java\\jdk-17.0.2";
}
if (!process.env.GRADLE_USER_HOME && windows) {
  process.env.GRADLE_USER_HOME = "C:\\gradle-home";
}

const children = [];
let stopping = false;

const backend = start(
  windows ? "cmd.exe" : "./gradlew",
  windows ? ["/c", "gradlew.bat", "bootRun", "--args=--spring.profiles.active=dev"] : ["bootRun", "--args=--spring.profiles.active=dev"],
  resolve(root, "backend"),
);
const frontend = start(
  windows ? "cmd.exe" : "pnpm",
  windows ? ["/c", "pnpm", "dev"] : ["dev"],
  resolve(root, "frontend"),
);

for (const child of children) {
  child.on("exit", (code, signal) => {
    if (stopping) return;
    stopping = true;
    stopAll();
    process.exit(code ?? (signal ? 1 : 0));
  });
}

process.on("SIGINT", stopAndExit);
process.on("SIGTERM", stopAndExit);

function loadEnv(file) {
  if (!existsSync(file)) return;
  for (const line of readFileSync(file, "utf8").split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;
    const split = trimmed.indexOf("=");
    if (split < 1) continue;
    const key = trimmed.slice(0, split).trim();
    const value = trimmed.slice(split + 1).trim();
    if (process.env[key] === undefined) process.env[key] = value;
  }
}

function start(command, args, cwd) {
  const child = spawn(command, args, {
    cwd,
    env: process.env,
    stdio: "inherit",
  });
  children.push(child);
  return child;
}

function stopAndExit() {
  if (stopping) return;
  stopping = true;
  stopAll();
  process.exit(0);
}

function stopAll() {
  for (const child of children) {
    if (!child.pid) continue;
    if (windows) {
      spawn("taskkill", ["/pid", String(child.pid), "/t", "/f"], { stdio: "ignore" });
    } else {
      child.kill("SIGTERM");
    }
  }
}
