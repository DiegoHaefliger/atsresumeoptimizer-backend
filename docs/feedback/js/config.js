export const SUPABASE_URL = "https://wdkhbbbmjiocgbuumksu.supabase.co";
export const SUPABASE_KEY = "sb_publishable_AINIsvR3Ch0-TV42m7uqlA_kSBXgRtV";
export const BUCKET = "feedback-screenshots";
export const REPO = "DiegoHaefliger/atsresumeoptimizer";
export const GITHUB_API = "https://api.github.com/repos/" + REPO;

export const db = window.supabase.createClient(SUPABASE_URL, SUPABASE_KEY);
