import {BigQuery} from "@google-cloud/bigquery";
import {initializeApp} from "firebase-admin/app";
import {getFirestore, Timestamp} from "firebase-admin/firestore";
import {onSchedule} from "firebase-functions/v2/scheduler";
import {logger} from "firebase-functions";
import {defineString} from "firebase-functions/params";

initializeApp();

const analyticsDataset = defineString("ANALYTICS_DATASET", {
  description: "BigQuery dataset in PROJECT_ID.analytics_PROPERTY_ID form",
});

export const aggregateLeaderboard = onSchedule("every 60 minutes", async () => {
  const dataset = analyticsDataset.value();

  // Dataset is deployment configuration, not client-supplied data. Validate it before
  // interpolating it into BigQuery's table identifier.
  if (!/^[a-z][a-z0-9-]{4,28}[a-z0-9]\.analytics_[0-9]+$/.test(dataset)) {
    throw new Error("ANALYTICS_DATASET must be PROJECT_ID.DATASET_ID");
  }

  const query = `
    SELECT
      (SELECT value.string_value FROM UNNEST(event_params) WHERE key = 'game_id') AS game_id,
      COUNT(DISTINCT (
        SELECT value.string_value FROM UNNEST(event_params) WHERE key = 'run_key'
      )) AS plays
    FROM \`${dataset}.events_*\`
    WHERE event_name = 'game_started'
      AND (SELECT value.string_value FROM UNNEST(event_params) WHERE key = 'game_id') IS NOT NULL
      AND (SELECT value.string_value FROM UNNEST(event_params) WHERE key = 'run_key') IS NOT NULL
    GROUP BY game_id
    ORDER BY plays DESC, game_id ASC`;
  const [rows] = await new BigQuery().query({query});
  const games = rows.map((row) => ({
    game_id: String(row.game_id),
    plays: Number(row.plays),
  }));

  await getFirestore().doc("leaderboards/current").set({
    updated_at: Timestamp.now(),
    games,
  });
  logger.info("Updated game leaderboard", {gameCount: games.length});
});
