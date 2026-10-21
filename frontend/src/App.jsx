import { useState } from 'react';
import { Routes, Route } from 'react-router-dom';
import Contracts from './pages/Contracts';
import CreateContract from './pages/CreateContract';
import { signContract, validateContract } from './contracts/contractState';
import RolePicker from './pages/RolePicker';
import Signup from './pages/Signup';
import Login from './pages/Login';
import Welcome from './pages/Welcome';
import FindMatches from './pages/FindMatches';
import MaterialEstimate from './pages/MaterialEstimate';
import MaterialEstimateView from './pages/MaterialEstimateView';
import ContractReview from './pages/ContractReview';
import SubmitQuote from './pages/SubmitQuote';
import Quotes from './pages/Quotes';
import QuoteDetails from './pages/QuoteDetails';
import Favorites from './pages/Favorites';
import QuotesSent from './pages/QuotesSent';
import NewProject from './pages/NewProject';
import Projects from './pages/Projects';
import OpenProjects from './pages/OpenProjects';
import Profile from './pages/Profile';
import Availability from './pages/Availability';
import ScheduleJob from './pages/ScheduleJob';
import Schedule from './pages/Schedule';
import UpdateJobStatus from './pages/UpdateJobStatus';
import JobStatus from './pages/JobStatus';

function App() {
  // Shared across routes and account switches in this tab; cleared on reload.
  const [contracts, setContracts] = useState([]);

  function createContract(fields, user) {
    if (user?.role !== 'contractor' || user.id == null || validateContract(fields)) return;
    const details = Object.fromEntries(Object.entries(fields).map(([key, value]) => [key, value.trim()]));
    const contract = {
      ...details, id: crypto.randomUUID(), contractorId: user.id,
      cost: Number(details.cost).toFixed(2),
      startDateLabel: details.startDate, endDateLabel: details.endDate,
      terms: details.terms.split('\n').map(term => term.trim()).filter(Boolean),
      signature: null,
    };
    setContracts(previous => [...previous, contract]);
  }

  function handleSign(id, user, name, agreed) {
    const date = new Date().toISOString();
    setContracts(previous => signContract(previous, id, user, name, agreed, date));
  }

  return (
    <Routes>
      <Route path="/" element={<RolePicker />} />
      <Route path="/signup/:role" element={<Signup />} />
      <Route path="/login/:role" element={<Login />} />
      <Route path="/welcome" element={<Welcome />} />
      <Route path="/find-matches" element={<FindMatches />} />
      <Route path="/material-estimate" element={<MaterialEstimate />} />
      <Route path="/material-estimates" element={<MaterialEstimateView />} />
      <Route path="/contracts" element={<Contracts contracts={contracts} />} />
      <Route path="/contracts/new" element={<CreateContract onCreate={createContract} />} />
      <Route path="/contract-review" element={<ContractReview contracts={contracts} onSign={handleSign} />} />
      <Route path="/submit-quote" element={<SubmitQuote />} />
      <Route path="/quotes" element={<Quotes />} />
      <Route path="/quotes/:id" element={<QuoteDetails />} />
      <Route path="/favorites" element={<Favorites />} />
      <Route path="/quotes-sent" element={<QuotesSent />} />
      <Route path="/new-project" element={<NewProject />} />
      <Route path="/projects" element={<Projects />} />
      <Route path="/projects/:projectId/matches" element={<FindMatches />} />
      <Route path="/open-projects" element={<OpenProjects />} />
      <Route path="/profile" element={<Profile />} />
      <Route path="/availability" element={<Availability />} />
      <Route path="/schedule/new" element={<ScheduleJob />} />
      <Route path="/schedule" element={<Schedule />} />
      <Route path="/jobs/update" element={<UpdateJobStatus />} />
      <Route path="/jobs" element={<JobStatus />} />
    </Routes>
  );
}

export default App;
