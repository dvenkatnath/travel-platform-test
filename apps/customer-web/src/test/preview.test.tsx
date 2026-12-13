import { act, cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { PreviewApp } from "../preview/PreviewApp";
import { PREVIEW_MESSAGE, PREVIEW_READY, allowedOrigins, parsePreview } from "../preview/protocol";
import { experience } from "./fixtures";

afterEach(cleanup);

const CONSOLE = "http://localhost:5174";

const post = (data: unknown, origin = CONSOLE) =>
  act(() => { window.dispatchEvent(new MessageEvent("message", { data, origin })); });

describe("console live preview", () => {
  it("tells the console it is ready, then renders the draft it receives", () => {
    const target = { postMessage: vi.fn() } as unknown as Window;
    const { container } = render(<PreviewApp origins={[CONSOLE]} target={target} />);
    expect(target.postMessage).toHaveBeenCalledWith({ type: PREVIEW_READY }, CONSOLE);

    post({ type: PREVIEW_MESSAGE, experience: experience("VIVID", ["SEARCH", "BALANCE"]) });
    expect(container.querySelector(".app")?.className).toContain("theme-vivid");
    const labels = [...container.querySelectorAll("main > section")].map((s) => s.getAttribute("aria-label"));
    expect(labels).toEqual(["Search flights", "Points balance"]);
    expect(screen.getByText("24,000")).toBeTruthy();

    post({ type: PREVIEW_MESSAGE, experience: experience("CLASSIC", ["BALANCE", "SEARCH"]) });
    expect(container.querySelector(".app")?.className).toContain("theme-classic");
  });

  it("ignores messages from other origins and malformed drafts", () => {
    const target = { postMessage: vi.fn() } as unknown as Window;
    const { container } = render(<PreviewApp origins={[CONSOLE]} target={target} />);
    post({ type: PREVIEW_MESSAGE, experience: experience("VIVID") }, "https://evil.example");
    expect(container.querySelector(".app")).toBeNull();
  });

  it("validates drafts strictly", () => {
    const good = experience("PREMIUM");
    expect(parsePreview({ type: PREVIEW_MESSAGE, experience: good })).not.toBeNull();
    expect(parsePreview({ type: "other", experience: good })).toBeNull();
    expect(parsePreview({ type: PREVIEW_MESSAGE, experience: { ...good, branding: { ...good.branding, primaryColor: "red" } } })).toBeNull();
    expect(parsePreview({ type: PREVIEW_MESSAGE, experience: { ...good, layout: { version: 1, widgets: ["SEARCH", "SCRIPT"] } } })).toBeNull();
    expect(allowedOrigins("https://a.example, https://b.example")).toEqual(["https://a.example", "https://b.example"]);
    expect(allowedOrigins(undefined)).toEqual([CONSOLE]);
  });
});
