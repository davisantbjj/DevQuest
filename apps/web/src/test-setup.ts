import "@testing-library/jest-dom/vitest";
import "fake-indexeddb/auto";
import { cleanup } from "@testing-library/react";
import { afterEach } from "vitest";
import { clearLessons } from "./offline/store.ts";

afterEach(async () => {
  cleanup();
  await clearLessons();
});
