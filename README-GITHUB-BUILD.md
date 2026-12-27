# Build REALSOUND Ultimate on GitHub Actions

## Upload the project

1. Create a GitHub repository.
2. Extract this ZIP file.
3. Upload **all files and folders inside the extracted project** to the repository root (the `.github` folder must remain at the root).
4. Commit to the `main` branch.

## Run the build

Open the repository's **Actions** tab and select **REALSOUND Ultimate Build**. It runs automatically on pushes and pull requests. You can also select **Run workflow** to start it manually.

The workflow installs Temurin Java 25 and Gradle 9.2.1, runs the tests, builds the shaded JAR, and checks that the SQLite JDBC driver is bundled.

## Download the JAR

After a successful run:

1. Open the completed workflow run.
2. Scroll to **Artifacts**.
3. Download `REALSOUND-Ultimate-1.0.1-dev`.
4. Extract the downloaded artifact to get `REALSOUND-Ultimate-1.0.1-dev.jar`.

## Important

A successful CI build proves that this source compiles and its automated tests pass in GitHub's runner. It does **not** prove that the plugin works on a live Paper server or that the resource pack loads correctly in a Minecraft client. Those still require a server/client test.
