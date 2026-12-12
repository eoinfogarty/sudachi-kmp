// Match the published package path when running from local project sources.
const worker = require("path").resolve(__dirname, "kotlin/ie/redstar/sudachi/worker.mjs");
if (require("fs").existsSync(worker)) {
    config.resolve.alias = { "sudachi-kmp-wasm-js/ie/redstar/sudachi/worker.mjs": worker };
}
