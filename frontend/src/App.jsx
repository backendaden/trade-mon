import { Routes, Route } from 'react-router-dom';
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

function App() {
  return (
    <Routes>
      <Route path="/" element={<RolePicker />} />
      <Route path="/signup/:role" element={<Signup />} />
      <Route path="/login/:role" element={<Login />} />
      <Route path="/welcome" element={<Welcome />} />
      <Route path="/find-matches" element={<FindMatches />} />
      <Route path="/material-estimate" element={<MaterialEstimate />} />
      <Route path="/material-estimates" element={<MaterialEstimateView />} />
      <Route path="/contract-review" element={<ContractReview />} />
      <Route path="/submit-quote" element={<SubmitQuote />} />
      <Route path="/quotes" element={<Quotes />} />
      <Route path="/quotes/:id" element={<QuoteDetails />} />
      <Route path="/favorites" element={<Favorites />} />
      <Route path="/quotes-sent" element={<QuotesSent />} />
      <Route path="/new-project" element={<NewProject />} />
      <Route path="/projects" element={<Projects />} />
      <Route path="/projects/:projectId/matches" element={<FindMatches />} />
      <Route path="/open-projects" element={<OpenProjects />} />
    </Routes>
  );
}

export default App;
