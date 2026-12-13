import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import "./index.css";
import { App } from "./App";
import { apiTauri } from "./api/tauri";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App api={apiTauri} />
  </StrictMode>
);
