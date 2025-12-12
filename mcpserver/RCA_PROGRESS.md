# RCA Progress Updates - Real-time Frontend Integration

## Overview

The RCA flow now supports **real-time progress updates** using Server-Sent Events (SSE), allowing the frontend to show users exactly what's happening in the background - when logs are being fetched, database queries are executed, code is being searched, etc.

## API Endpoints

### 1. SSE Stream Endpoint (GET)

```bash
GET /mcp/rca/stream/{transactionId}?prompt=find%20the%20RCA&maxIterations=3&includeCode=true&includeLogs=true&includeConfigs=true
```

**Query Parameters:**
- `prompt` (optional): Analysis prompt (default: "find the RCA for this transaction")
- `maxIterations` (optional): Max LLM iterations (default: 3)
- `includeCode` (optional): Include code context (default: true)
- `includeLogs` (optional): Include logs (default: true)
- `includeConfigs` (optional): Include configs (default: true)

### 2. SSE Stream Endpoint (POST)

```bash
POST /mcp/rca/stream
Content-Type: application/json

{
  "transactionId": "TXN123456",
  "prompt": "find the RCA for this transaction",
  "maxIterations": 3,
  "includeCode": true,
  "includeLogs": true,
  "includeConfigs": true
}
```

## Frontend Integration

### JavaScript/TypeScript Example

```javascript
// Connect to SSE stream
const eventSource = new EventSource(
  `http://localhost:8080/mcp/rca/stream/TXN123456?prompt=find%20the%20RCA`
);

// Listen for progress events
eventSource.addEventListener('STEP_STARTED', (event) => {
  const progress = JSON.parse(event.data);
  console.log(`[${progress.step}] ${progress.message} (${progress.progress}%)`);
  updateUI(progress);
});

eventSource.addEventListener('STEP_COMPLETED', (event) => {
  const progress = JSON.parse(event.data);
  console.log(`✓ Completed: ${progress.step} - ${progress.message}`);
  updateUI(progress);
});

eventSource.addEventListener('DATA_FETCHED', (event) => {
  const progress = JSON.parse(event.data);
  console.log(`📊 Data fetched: ${progress.message}`);
  updateUI(progress);
});

eventSource.addEventListener('LLM_QUERY', (event) => {
  const progress = JSON.parse(event.data);
  console.log(`🤖 LLM analyzing: ${progress.message}`);
  updateUI(progress);
});

eventSource.addEventListener('ERROR', (event) => {
  const progress = JSON.parse(event.data);
  console.error(`❌ Error: ${progress.message}`);
  updateUI(progress);
});

eventSource.addEventListener('COMPLETE', (event) => {
  const result = JSON.parse(event.data);
  console.log('✅ RCA Analysis Complete!', result);
  eventSource.close();
  showFinalResult(result);
});

// Handle connection errors
eventSource.onerror = (error) => {
  console.error('SSE connection error:', error);
  eventSource.close();
};
```

### React Example

```jsx
import { useState, useEffect } from 'react';

function RcaAnalysis({ transactionId }) {
  const [progress, setProgress] = useState([]);
  const [currentStep, setCurrentStep] = useState(null);
  const [result, setResult] = useState(null);

  useEffect(() => {
    const eventSource = new EventSource(
      `http://localhost:8080/mcp/rca/stream/${transactionId}`
    );

    eventSource.addEventListener('STEP_STARTED', (event) => {
      const data = JSON.parse(event.data);
      setCurrentStep(data);
      setProgress(prev => [...prev, data]);
    });

    eventSource.addEventListener('STEP_COMPLETED', (event) => {
      const data = JSON.parse(event.data);
      setCurrentStep(data);
      setProgress(prev => [...prev, data]);
    });

    eventSource.addEventListener('DATA_FETCHED', (event) => {
      const data = JSON.parse(event.data);
      setProgress(prev => [...prev, data]);
    });

    eventSource.addEventListener('COMPLETE', (event) => {
      const data = JSON.parse(event.data);
      setResult(data);
      eventSource.close();
    });

    eventSource.onerror = () => {
      eventSource.close();
    };

    return () => {
      eventSource.close();
    };
  }, [transactionId]);

  return (
    <div>
      <h2>RCA Analysis Progress</h2>
      
      {currentStep && (
        <div className="current-step">
          <div className="progress-bar" style={{ width: `${currentStep.progress}%` }} />
          <p>{currentStep.message}</p>
          <small>{currentStep.step} - {currentStep.progress}%</small>
        </div>
      )}

      <div className="progress-log">
        {progress.map((event, index) => (
          <div key={index} className={`event ${event.eventType.toLowerCase()}`}>
            <span className="timestamp">{new Date(event.timestamp).toLocaleTimeString()}</span>
            <span className="step">{event.step}</span>
            <span className="message">{event.message}</span>
            {event.progress && <span className="progress">{event.progress}%</span>}
          </div>
        ))}
      </div>

      {result && (
        <div className="result">
          <h3>RCA Analysis Result</h3>
          <p>{result.rcaAnalysis}</p>
          <p>Iterations: {result.iterations}</p>
          <p>Data Fetched: {result.dataFetched.join(', ')}</p>
        </div>
      )}
    </div>
  );
}
```

## Progress Event Types

### Event Structure

```json
{
  "eventType": "STEP_STARTED",
  "step": "TRANSACTION_FETCH",
  "message": "Fetching transaction details from database...",
  "progress": 10,
  "timestamp": 1704110400000,
  "data": { ... }
}
```

### Event Types

1. **STEP_STARTED**: A new step has begun
   - Steps: `INITIALIZATION`, `TRANSACTION_FETCH`, `LOGS_FETCH`, `CODE_FETCH`, `CONFIG_FETCH`, `LLM_ANALYSIS`, `LLM_ITERATION`, `LLM_REFINEMENT`

2. **STEP_COMPLETED**: A step has finished
   - Same steps as above

3. **DATA_FETCHED**: Data has been retrieved
   - Examples: "LLM analyzing transaction data...", "Fetched 15 log entries"

4. **LLM_QUERY**: LLM is processing
   - "LLM analyzing transaction data..."

5. **ERROR**: An error occurred
   - Contains error message

6. **COMPLETE**: Final result ready
   - Contains full `RcaResponse` object

## Progress Steps

| Step | Progress | Description |
|------|----------|-------------|
| INITIALIZATION | 0% | Starting RCA analysis |
| TRANSACTION_FETCH | 10-20% | Fetching transaction from database |
| LOGS_FETCH | 25-35% | Fetching logs from OpenSearch |
| CODE_FETCH | 40-50% | Searching code in ChromaDB |
| CONFIG_FETCH | 55-65% | Fetching merchant configurations |
| LLM_ANALYSIS | 70-80% | Initial LLM analysis |
| LLM_ITERATION | 80-95% | LLM refinement iterations |
| FINALIZATION | 100% | Analysis complete |

## Example Event Flow

```
STEP_STARTED: INITIALIZATION (0%)
  → "Starting RCA analysis for transaction: TXN123456"

STEP_STARTED: TRANSACTION_FETCH (10%)
  → "Fetching transaction details from database..."

STEP_COMPLETED: TRANSACTION_FETCH (20%)
  → "Transaction details fetched successfully"

STEP_STARTED: LOGS_FETCH (25%)
  → "Fetching related logs from OpenSearch..."

DATA_FETCHED: LOGS_FETCH
  → "Fetched 15 log entries"

STEP_COMPLETED: LOGS_FETCH (35%)
  → "Fetched 15 log entries"

STEP_STARTED: CODE_FETCH (40%)
  → "Searching relevant code in ChromaDB..."

STEP_COMPLETED: CODE_FETCH (50%)
  → "Code context retrieved"

STEP_STARTED: CONFIG_FETCH (55%)
  → "Fetching merchant configurations from database..."

STEP_COMPLETED: CONFIG_FETCH (65%)
  → "Merchant configurations fetched"

STEP_STARTED: LLM_ANALYSIS (70%)
  → "Sending data to LLM for initial analysis..."

DATA_FETCHED: LLM_QUERY (75%)
  → "LLM analyzing transaction data..."

STEP_COMPLETED: LLM_ANALYSIS (80%)
  → "Initial LLM analysis completed"

STEP_STARTED: LLM_ITERATION (85%)
  → "Checking if LLM needs more information (iteration 2)..."

DATA_FETCHED: ADDITIONAL_DATA
  → "LLM requested more information, fetching additional data..."

STEP_STARTED: LLM_REFINEMENT
  → "Refining analysis with additional data..."

STEP_COMPLETED: LLM_REFINEMENT
  → "Analysis refined (iteration 2)"

STEP_COMPLETED: FINALIZATION (100%)
  → "RCA analysis completed successfully"

COMPLETE
  → Full RcaResponse object
```

## UI Components Suggestions

### Progress Bar
```jsx
<div className="progress-container">
  <div className="progress-bar" style={{ width: `${progress}%` }} />
  <span>{progress}%</span>
</div>
```

### Step Indicator
```jsx
<div className="steps">
  {steps.map(step => (
    <div key={step} className={`step ${isActive(step) ? 'active' : ''} ${isComplete(step) ? 'complete' : ''}`}>
      {step}
    </div>
  ))}
</div>
```

### Event Log
```jsx
<div className="event-log">
  {events.map(event => (
    <div className={`event ${event.eventType}`}>
      <Icon type={event.eventType} />
      <span>{event.message}</span>
      <span className="time">{formatTime(event.timestamp)}</span>
    </div>
  ))}
</div>
```

## Benefits

1. **Real-time Feedback**: Users see exactly what's happening
2. **Better UX**: No "black box" - transparent process
3. **Progress Tracking**: Visual progress bars and step indicators
4. **Error Visibility**: Immediate error notifications
5. **Debugging**: Easy to see where issues occur

## Fallback: Polling Endpoint

If SSE is not available, you can still use the regular `/mcp/rca` endpoint and poll for status, but you won't get real-time updates.

