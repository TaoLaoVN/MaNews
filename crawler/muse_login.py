"""One-time login helper for the MuseWeb provider.

Run it on a machine with a screen:   python muse_login.py muse_state.json
A Chromium window opens on muse.ai: log in yourself (OTP etc.). When the chat box appears the session
(cookies + local storage) is saved to the given file. Copy that file to the server and point MUSE_WEB_STATE
at it. The file is a login credential: keep it out of git and chmod 600 it.
"""
import os
import sys

from playwright.sync_api import sync_playwright

CHAT_INPUT = "textarea"  # the chat box is the only textarea; its aria-label is localized, so do not match it


def main() -> int:
    out = sys.argv[1] if len(sys.argv) > 1 else "muse_state.json"
    with sync_playwright() as pw:
        try:  # prefer the installed Chrome (no extra download); fall back to Playwright's Chromium
            browser = pw.chromium.launch(headless=False, channel="chrome")
        except Exception:
            browser = pw.chromium.launch(headless=False)
        context = browser.new_context()
        page = context.new_page()
        page.goto("https://muse.ai/")
        print("Log in to muse.ai in the opened window (waiting up to 10 minutes)...")
        page.wait_for_selector(CHAT_INPUT, timeout=600000)
        context.storage_state(path=out)
        browser.close()
    try:
        os.chmod(out, 0o600)
    except OSError:
        pass
    print(f"Saved session to {out}. Do not commit it.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
