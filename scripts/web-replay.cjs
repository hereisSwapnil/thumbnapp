// Host-only synthetic replay. Run after :app:compileDebugKotlin, see docs/web-replay.md.
const { execFileSync } = require("node:child_process");
const { createHash } = require("node:crypto");
const { readFileSync, mkdtempSync, rmSync } = require("node:fs");
const { tmpdir } = require("node:os");
const { join, delimiter } = require("node:path");

process.chdir(join(__dirname, ".."));
const revision = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84";
const maven = "https://repo.maven.apache.org/maven2";
const cache = mkdtempSync(join(tmpdir(), "thumbnapp-web-"));

function checked(file, digest, url) {
  if (url) execFileSync("curl", ["-fsSL", "--max-time", "90", "--retry", "2", url, "-o", file]);
  const data = readFileSync(file);
  if (createHash("sha256").update(data).digest("hex") !== digest) throw Error("Unexpected file " + file);
  return data;
}

function replay() {
  const wasm = checked(join(cache, "tinyasr.wasm"), "feaf674f85b66ff80243397f3c10f103d5eef92ffae277490601ea45af2eb0e7",
    `https://raw.githubusercontent.com/dkaraush/tinyasr/${revision}/web/tinyasr.wasm`);
  const json = join(cache, "json.jar"), kotlin = join(cache, "kotlin.jar");
  checked(json, "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed",
    maven + "/org/json/json/20240303/json-20240303.jar");
  checked(kotlin, "9c67cc79efd6b9215b49d2a4308f5f3433537376c7c88e89bdd6729bd096e61a",
    maven + "/org/jetbrains/kotlin/kotlin-stdlib/2.2.10/kotlin-stdlib-2.2.10.jar");

  const api = new WebAssembly.Instance(new WebAssembly.Module(wasm), {
    env: { now: () => performance.now() / 1000 }
  }).exports;
  function copy(bytes) {
    const ptr = api.tinyasr_alloc(bytes.length);
    Buffer.from(api.memory.buffer, ptr, bytes.length).set(bytes);
    return [ptr, bytes.length];
  }
  function events(ptr) {
    if (!ptr) throw Error("Native session returned no data");
    const bytes = Buffer.from(api.memory.buffer, ptr);
    return JSON.parse(bytes.toString("utf8", 0, bytes.indexOf(0)));
  }

  const assets = "android/native/out/assets/";
  const pack = copy(checked(assets + "en-ru-uk.tzf", "78ab8bfdf294829dcc804ec9403283bb9ce4e69483ea59812c49ea5934b7ee69"));
  const vad = copy(checked(assets + "silero_vad.onnx", "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31"));
  const model = api.tinyasr_load(...pack, ...vad, 0, 0);
  if (!model) throw Error("Could not load speech models");
  api.tinyasr_dealloc(...pack);
  api.tinyasr_dealloc(...vad);
  const [english] = copy(Buffer.from("en\0"));
  const block = api.tinyasr_alloc(640 * 4);
  const voices = ["Samantha", "Daniel", "Rishi", "Karen", "Moira", "Aman"];
  const clips = ["phrase", "accuracy-Vocabulary", ...voices.flatMap(v => ["accuracy-" + v, "accuracy-fast-" + v])];
  const traces = [];
  for (const beam of [1, 2]) {
    for (const clip of clips) {
      const pcm = readFileSync("android/app/src/androidTest/assets/" + clip + ".pcm");
      if (!pcm.length || pcm.length % 2) throw Error("Invalid PCM " + clip);
      const session = api.tinyasr_session_new(model, english, api.tinyasr_clock(), beam, 0, 0, 0);
      if (!session) throw Error("Could not create session");
      const batches = [];
      for (let pos = 0; pos < pcm.length; pos += 1280) {
        const count = Math.min(640, (pcm.length - pos) / 2);
        const samples = new Float32Array(api.memory.buffer, block, count);
        for (let i = 0; i < count; i++) samples[i] = pcm.readInt16LE(pos + i * 2) / 32768;
        const batch = events(api.tinyasr_session_push(session, block, count));
        if (batch.length) batches.push(batch);
      }
      batches.push(events(api.tinyasr_session_finish(session)));
      api.tinyasr_session_free(session);
      traces.push({clip, beam, batches});
    }
  }
  api.tinyasr_free(model);
  const cp = ["android/app/build/tmp/kotlin-classes/debug", json, kotlin].join(delimiter);
  execFileSync("java", ["-cp", cp, "scripts/WebReplay.java"], {
    input: JSON.stringify(traces), stdio: ["pipe", "inherit", "inherit"]
  });
}

try {
  replay();
} finally {
  rmSync(cache, { recursive: true, force: true });
}
