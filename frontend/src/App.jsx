import { Routes, Route } from 'react-router-dom';
import RolePicker from './pages/RolePicker';
import Signup from './pages/Signup';
import Login from './pages/Login';
import Welcome from './pages/Welcome';
import FindMatches from './pages/FindMatches';
import MaterialEstimate from './pages/MaterialEstimate';
import MaterialEstimateView from './pages/MaterialEstimateView';
import SubmitQuote from './pages/SubmitQuote';
import Quotes from './pages/Quotes';
import QuoteDetails from './pages/QuoteDetails';
import Favorites from './pages/Favorites';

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
      <Route path="/submit-quote" element={<SubmitQuote />} />
      <Route path="/quotes" element={<Quotes />} />
      <Route path="/quotes/:id" element={<QuoteDetails />} />
      <Route path="/favorites" element={<Favorites />} />
    </Routes>
  );
}

export default App;
