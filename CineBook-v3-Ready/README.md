# 🎬 CineBook — Movie Ticket Booking System

**A full-stack web application for discovering movies, reserving seats and pre-booking upcoming releases.**

CineBook is an educational movie ticket booking project built with React.js and Java. It provides a responsive interface for browsing Hollywood, Bollywood and Tollywood films, creating an account, selecting a showtime and seats, and managing reservations.

> **Project status:** Functional local demo. Cinema schedules, ticket prices, reservations and checkout are simulated. No real tickets are issued or payments collected.

## ✨ Features

- **Movie discovery:** Real movie titles, local thumbnail artwork, cast, director, genre, language and release information.
- **Search and filters:** Search by movie title, actor, director or genre; browse by film industry, filter by genre, sort and paginate.
- **Upcoming movies:** Expected release dates and advance-reservation options.
- **Account management:** Registration, login, logout and account-specific booking history.
- **Interactive seat selection:** Date and showtime selection, seat availability, total-price calculation and server-side duplicate-seat protection.
- **Booking confirmation:** Unique reference numbers, downloadable text ticket confirmations and reservation history.
- **Responsive UI:** Dark cinema-inspired design with mobile-friendly layouts.
- **Ready-to-run edition:** Precompiled React frontend served by Java, without requiring an npm installation.

## 🎞️ Movie Catalog

| Film industry | Released films | Upcoming films |
| --- | ---: | ---: |
| Hollywood | 200 | 3 |
| Bollywood | 200 | 3 |
| Tollywood | 200 | 3 |
| **Total** | **600** | **9** |

The catalog includes **609 movie records and 609 local movie thumbnails**. Counts above represent the snapshot assembled on **17 December 2026**. Upcoming titles automatically move into the released collection when their stored expected release dates arrive. Release dates may change and are not live cinema listings. Original language and production country are used as a practical approximation of film industry.

## 🛠️ Technology Stack

| Layer | Technology |
| --- | --- |
| Frontend | HTML5, CSS3, JavaScript (ES6+), React.js 18 |
| Build tooling | Vite 6 |
| Backend | Java 17+, Java HTTP Server |
| API | REST-style HTTP endpoints and JSON |
| Data storage | UTF-8 TSV files (catalog, users and bookings) |
| Authentication | Salted PBKDF2 password hashes and HttpOnly session cookies |
| Testing | Python 3 API integration tests |

## 🚀 Getting Started

### Option 1 — Run the ready-to-run version on Windows (recommended)

**Requirement:** Java JDK 17 or newer.

1. Download or clone this repository, then open the folder containing `backend`, `frontend` and `START-CINEBOOK.bat`. If the repository contains a nested `CineBook-v3-Ready` folder, open that folder first.
2. Verify that Java is installed:

   ```powershell
   java -version
   javac -version
   ```

3. Confirm that the bundled frontend is present:

   ```powershell
   Test-Path frontend\dist\index.html
   ```

4. If the command returns `True`, double-click `START-CINEBOOK.bat` or run it in PowerShell:

   ```powershell
   .\START-CINEBOOK.bat
   ```

5. Wait for the Java server to start. Keep its terminal open and visit **[http://localhost:8090](http://localhost:8090)**.

No Node.js or npm installation is necessary when the precompiled `frontend/dist` folder is included. If the check returns `False`, use Option 2 to build the frontend or obtain the ready-to-run distribution.

### Option 2 — Run from source for development

**Requirements:** Java JDK 17+, Node.js 20+ (LTS) and npm.

Open two terminals from the actual project folder.

**Terminal 1 — Java backend:**

```powershell
cd backend
.\start.bat
```

**Terminal 2 — React frontend:**

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

Open **[http://localhost:5173](http://localhost:5173)** or the local URL displayed by Vite. In development, the backend listens on port 8080 and Vite proxies API requests to it.

To build the frontend for the ready-to-run launcher, run `npm.cmd run build` inside `frontend`. Stop the development servers before launching the bundled app.

On macOS or Linux, run `cd backend && bash start.sh` and, in a separate shell from the project root, `cd frontend && npm ci && npm run dev`.

## 📂 Project Structure

```text
CineBook-v3-Ready/
├── backend/
│   ├── catalog/
│   │   ├── movies.tsv
│   │   └── poster-sources.tsv
│   ├── data/                  # Private data, generated at runtime
│   ├── src/
│   │   └── CineBookServer.java
│   ├── start.bat
│   ├── start.sh
│   └── test_api.py
├── frontend/
│   ├── public/posters/        # Movie artwork and fallback images
│   ├── src/
│   │   ├── main.jsx
│   │   └── styles.css
│   ├── dist/                 # Optional precompiled frontend
│   ├── index.html
│   ├── package.json
│   ├── package-lock.json
│   └── vite.config.js
├── START-CINEBOOK.bat
├── START-DEVELOPMENT.bat
├── POSTER_CREDITS.md
├── .gitignore
└── README.md
```

## 🎟️ Booking Workflow

1. Create an account or sign in using test credentials.
2. Browse the movie catalog or open the **Upcoming** section.
3. Select **Book tickets** or **Pre-book tickets**.
4. Choose an eligible show date, showtime and up to eight available seats.
5. Review the simulated ticket price and confirm the booking.
6. Save the booking reference, download the text confirmation and view it under **My bookings**.

Advance reservations are only available on or after a film's stored expected release date. The server validates the date, seats and price before saving the reservation.

## 🔗 API Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | `/api/movies` | Retrieve movie catalog and release status |
| GET | `/api/showtimes?movie=ID` | Retrieve eligible dates and showtimes |
| GET | `/api/seats?show=ID_DATE_TIME` | Retrieve seat availability and price |
| POST | `/api/register` | Register a user |
| POST | `/api/login` | Sign in |
| GET | `/api/me` | Retrieve the signed-in account |
| POST | `/api/logout` | Sign out |
| POST | `/api/bookings` | Create a booking or advance reservation |
| GET | `/api/my-bookings` | Retrieve account-specific bookings |
| POST | `/api/lookup` | Retrieve an owned reservation by reference |

## 🧪 Testing

With Java JDK and Python 3 installed, run this from the project root:

```powershell
python backend/test_api.py
```

Development verification included API integration tests, production frontend compilation, all 609 movie poster responses, browser search and filtering, account registration, advance booking, booking history and a mobile-width layout. The ready-to-run bundle was tested with Java alone on Linux; the Windows launcher was provided but not executed in that test environment.

## 📌 Future Enhancements

- SQL database integration and transactional inventory management.
- Administrator dashboard for cinemas, movies, schedules and bookings.
- Live movie listings from an authorized data provider.
- Verified payment gateway, refunds and electronic ticket delivery.
- Production authentication, email verification and public hosting.

## 🔒 Privacy, Data and Artwork Credits

CineBook stores local test accounts and reservation data in `backend/data`. Do not commit those records, credentials or API keys. Do not publish the educational server as a real booking platform without appropriate production security and privacy controls.

- Movie metadata: [TMDB/IMDb dataset by HenryWaltson](https://huggingface.co/datasets/HenryWaltson/TMDB-IMDB-Movies-Dataset).
- Per-film image and release-date sources: `backend/catalog/poster-sources.tsv` and `backend/catalog/movies.tsv`.
- Additional artwork attribution: `POSTER_CREDITS.md`.

Movie posters and promotional artwork belong to their respective rights holders. The project does not claim a redistribution license or affiliation with TMDB, IMDb, film studios or cinemas. Verify artwork and dataset permissions before making the repository public or redistributing the project.

## 👨‍💻 Author

**Rishav Rao**  
Academic project — Movie Ticket Booking Web Application
