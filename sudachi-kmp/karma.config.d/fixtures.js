// Serve test data as files, without importing it into the browser bundle.
for (const name of ["system.dic.gz", "sudachi-corpus-reference.json"]) {
    config.files.push({ pattern: "kotlin/" + name, included: false, watched: false });
}
config.proxies = { ...config.proxies, "/system.dic.gz": "/base/kotlin/system.dic.gz" };
config.client.mocha = { timeout: 120000 };
config.browserNoActivityTimeout = 150000;

// The library's own tests use its local resources instead of a Maven package.
config.webpack.resolve.alias = {
    "sudachi-kmp-wasm-js/ie/redstar/sudachi/worker.mjs":
        require("path").resolve(__dirname, "kotlin/ie/redstar/sudachi/worker.mjs")
};
