# Rungika - Remittance Application

## Description

This project consists of a frontend and backend application for a remittance platform.

## Running the Application

### Email configuration

Set this environment variable before running the backend:

```bash
export RESEND_API_KEY=your_resend_api_key
```

Optionally set the sender address used by the application:

```bash
export RESEND_FROM_EMAIL=hello@yourdomain.com
```

### Frontend

```bash
cd frontend
npm ci
npm start
```

### Backend

```bash
cd backend
gradle bootRun
.\gradlew.bat bootRun
```

## Used Third-party Tools

- Stripe
- exchangerate-api.com
- resend.com

### Destinations and cash pickup

Select Burundi for BIF or USD and Rwanda for RWF or USD. The calculator uses
a 1:1 rate for USD to USD and the exchange rate feed for CAD to USD.

Cash pickup includes all transfer banks in the selected country. Burundi also offers
COOPEC and Régie Nationale des Postes. Rwanda also offers SACCO. USD payouts
use the same country-specific list.

Paid orders enter the existing manual review queue. Operators must coordinate pickup approval, recipient
notification and collection with the partner. There is no automated payout connection.
