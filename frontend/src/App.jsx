import { Routes, Route } from 'react-router-dom';
import RolePicker from './pages/RolePicker';
import Signup from './pages/Signup';
import Login from './pages/Login';
import Welcome from './pages/Welcome';
import FindMatches from './pages/FindMatches';
import MaterialEstimate from './pages/MaterialEstimate';
import MaterialEstimateView from './pages/MaterialEstimateView';
import ContractReview from './pages/ContractReview';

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
    </Routes>
  );
}

export default App;
