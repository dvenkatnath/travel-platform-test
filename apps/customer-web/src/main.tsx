import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./App";
import { PreviewApp } from "./preview/PreviewApp";
import { allowedOrigins } from "./preview/protocol";
import "./styles.css";

const preview = new URLSearchParams(window.location.search).has("preview");

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    {preview ? <PreviewApp origins={allowedOrigins(import.meta.env.VITE_CONSOLE_ORIGINS)} /> : <App />}
  </StrictMode>,
);
